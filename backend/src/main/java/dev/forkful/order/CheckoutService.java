package dev.forkful.order;

import dev.forkful.auth.CurrentUser;
import dev.forkful.cart.Cart;
import dev.forkful.cart.CartRepository;
import dev.forkful.cart.CartService;
import dev.forkful.cart.CartService.Priced;
import dev.forkful.cart.Pricing.Line;
import dev.forkful.common.ApiException;
import dev.forkful.order.OrderDtos.CheckoutRequest;
import dev.forkful.order.OrderDtos.OrderView;
import dev.forkful.order.PaymentGateway.PaymentDeclinedException;
import dev.forkful.outbox.OrderEvent;
import dev.forkful.outbox.OutboxWriter;
import dev.forkful.restaurant.RestaurantRepository;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Clock;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Turns the cart into an order. The flow is built for retries and races:
 *
 * <ol>
 *   <li>Same Idempotency-Key seen before? Return that order (a retry after a
 *       timeout must not order twice).</li>
 *   <li>Price the cart from the current menu (read-only transaction).</li>
 *   <li>Charge the card OUTSIDE any database transaction: a slow payment
 *       provider must not hold row locks or a connection. The gateway is
 *       idempotent per key, so a retry is not charged twice.</li>
 *   <li>In one transaction: check the cart did not change since it was
 *       priced, insert the order (a unique constraint on the key stops a
 *       concurrent duplicate), empty the cart and write the outbox event.</li>
 * </ol>
 * If step 4 fails after the charge, the charge is refunded.
 */
@Service
public class CheckoutService {
    private final OrderRepository orders;
    private final OrderStatusChangeRepository history;
    private final CartRepository carts;
    private final CartService cartService;
    private final RestaurantRepository restaurants;
    private final PaymentGateway payments;
    private final OutboxWriter outbox;
    private final OrderService orderService;
    private final Clock clock;
    private final TransactionTemplate tx;
    private final TransactionTemplate readTx;
    private final Timer checkoutTimer;
    private final MeterRegistry metrics;

    public CheckoutService(OrderRepository orders, OrderStatusChangeRepository history, CartRepository carts,
            CartService cartService, RestaurantRepository restaurants, PaymentGateway payments, OutboxWriter outbox,
            OrderService orderService, Clock clock, PlatformTransactionManager txManager, MeterRegistry metrics) {
        this.orders = orders;
        this.history = history;
        this.carts = carts;
        this.cartService = cartService;
        this.restaurants = restaurants;
        this.payments = payments;
        this.outbox = outbox;
        this.orderService = orderService;
        this.clock = clock;
        this.tx = new TransactionTemplate(txManager);
        this.readTx = new TransactionTemplate(txManager);
        this.readTx.setReadOnly(true);
        this.metrics = metrics;
        this.checkoutTimer = Timer.builder("forkful.checkout.duration").description("Checkout latency")
                .publishPercentileHistogram().register(metrics);
    }

    public record Result(OrderView order, boolean replayed) {}

    public Result checkout(CurrentUser user, String idempotencyKey, CheckoutRequest req) {
        if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.length() > 100) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "idempotency_key_required",
                    "Send a unique Idempotency-Key header (max 100 chars) with every checkout.");
        }
        return checkoutTimer.record(() -> {
            Result replay = existing(user, idempotencyKey);
            if (replay != null) return replay;

            Priced priced = readTx.execute(s -> {
                Cart cart = carts.findByCustomerId(user.id()).orElse(null);
                if (cart == null || cart.isEmpty()) throw ApiException.unprocessable("cart_empty", "Your cart is empty.");
                return cartService.price(cart);
            });
            if (!priced.restaurant().isOpen()) {
                throw ApiException.conflict("restaurant_closed", priced.restaurant().getName() + " is closed right now.");
            }
            for (Line line : priced.quote().lines()) {
                if (!line.available()) throw ApiException.conflict("item_unavailable", line.name() + " is no longer available.");
            }

            String paymentRef;
            try {
                paymentRef = payments.charge(user.id(), idempotencyKey, priced.quote().total(), req.paymentToken());
            } catch (PaymentDeclinedException e) {
                metrics.counter("forkful.checkout.declined").increment();
                throw new ApiException(HttpStatus.PAYMENT_REQUIRED, "payment_declined", e.getMessage());
            }

            try {
                UUID orderId = tx.execute(s -> placeOrder(user, idempotencyKey, req, priced, paymentRef));
                metrics.counter("forkful.orders.placed").increment();
                return new Result(orderService.get(orderId, user), false);
            } catch (DataIntegrityViolationException e) {
                // A concurrent request with the same key won the insert; it used the same charge.
                Result winner = existing(user, idempotencyKey);
                if (winner != null) return winner;
                payments.refund(paymentRef);
                throw e;
            } catch (RuntimeException e) {
                payments.refund(paymentRef);
                throw e;
            }
        });
    }

    private Result existing(CurrentUser user, String key) {
        return orders.findByCustomerIdAndIdempotencyKey(user.id(), key)
                .map(o -> new Result(orderService.get(o.getId(), user), true))
                .orElse(null);
    }

    private UUID placeOrder(CurrentUser user, String key, CheckoutRequest req, Priced priced, String paymentRef) {
        Cart cart = carts.findByCustomerId(user.id()).orElseThrow();
        if (cart.getVersion() != priced.cart().getVersion()) {
            throw ApiException.conflict("cart_changed", "Your cart changed during checkout. Please review it and try again.");
        }
        var q = priced.quote();
        var now = clock.instant();
        Order order = new Order(UUID.randomUUID(), user.id(), priced.restaurant().getId(), q.subtotal(), q.deliveryFee(),
                q.tax(), q.total(), paymentRef, key, req.deliveryAddress().trim(),
                req.note() == null || req.note().isBlank() ? null : req.note().trim(), now);
        for (Line l : q.lines()) {
            order.getItems().add(new OrderItem(l.menuItemId(), l.name(), l.unitPrice(), l.quantity(), l.lineTotal()));
        }
        orders.saveAndFlush(order); // unique (customer, key) is enforced here
        history.save(new OrderStatusChange(order.getId(), null, OrderStatus.PLACED, user.id(), now));
        cart.clear();
        carts.saveAndFlush(cart); // fails if the cart changed concurrently -> rollback + refund
        outbox.append(outbox.newEvent(OrderEvent.PLACED, order.getId(), order.getRestaurantId(), user.id(),
                OrderStatus.PLACED.name(), null, order.getTotal()));
        return order.getId();
    }
}
