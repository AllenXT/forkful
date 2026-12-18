package dev.forkful.order;

import dev.forkful.auth.CurrentUser;
import dev.forkful.auth.Role;
import dev.forkful.common.ApiException;
import dev.forkful.common.PageResponse;
import dev.forkful.order.OrderDtos.ItemView;
import dev.forkful.order.OrderDtos.OrderView;
import dev.forkful.order.OrderDtos.RestaurantRef;
import dev.forkful.order.OrderDtos.StatusStep;
import dev.forkful.outbox.OrderEvent;
import dev.forkful.outbox.OutboxWriter;
import dev.forkful.restaurant.Restaurant;
import dev.forkful.restaurant.RestaurantRepository;
import dev.forkful.review.ReviewRepository;
import java.time.Clock;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderService {
    /** What each role may do, on top of the state machine's own rules. */
    private static final Set<OrderStatus> RESTAURANT_MOVES =
            EnumSet.of(OrderStatus.ACCEPTED, OrderStatus.REJECTED, OrderStatus.PREPARING, OrderStatus.READY, OrderStatus.COMPLETED);
    private static final Set<OrderStatus> CUSTOMER_MOVES = EnumSet.of(OrderStatus.CANCELLED);

    private final OrderRepository orders;
    private final OrderStatusChangeRepository history;
    private final RestaurantRepository restaurants;
    private final ReviewRepository reviews;
    private final OutboxWriter outbox;
    private final PaymentGateway payments;
    private final Clock clock;

    public OrderService(OrderRepository orders, OrderStatusChangeRepository history, RestaurantRepository restaurants,
            ReviewRepository reviews, OutboxWriter outbox, PaymentGateway payments, Clock clock) {
        this.orders = orders;
        this.history = history;
        this.restaurants = restaurants;
        this.reviews = reviews;
        this.outbox = outbox;
        this.payments = payments;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResponse<OrderView> mine(CurrentUser user, int page, int size) {
        var result = orders.findByCustomerIdOrderByCreatedAtDesc(user.id(), PageRequest.of(page, size));
        Map<UUID, Restaurant> rs = restaurantsById(result.getContent().stream().map(Order::getRestaurantId).toList());
        return PageResponse.of(result, o -> view(o, rs.get(o.getRestaurantId()), user, false));
    }

    @Transactional(readOnly = true)
    public OrderView get(UUID orderId, CurrentUser user) {
        Order order = orders.findById(orderId).orElseThrow(() -> ApiException.notFound("Order"));
        Restaurant r = restaurants.findById(order.getRestaurantId()).orElseThrow();
        if (!canSee(order, r, user)) throw ApiException.notFound("Order"); // don't reveal it exists
        return view(order, r, user, true);
    }

    /** Orders for the caller's restaurants: active ones oldest-first (a kitchen queue), plus recent finished ones. */
    @Transactional(readOnly = true)
    public List<OrderView> kitchen(CurrentUser user, boolean active) {
        List<UUID> mine = restaurants.findByOwnerIdOrderByName(user.id()).stream().map(Restaurant::getId).toList();
        if (mine.isEmpty()) return List.of();
        List<Order> list = active
                ? orders.findByRestaurantIdInAndStatusInOrderByCreatedAtAsc(mine, OrderStatus.ACTIVE)
                : orders.findTop50ByRestaurantIdInAndStatusInOrderByUpdatedAtDesc(mine,
                        EnumSet.complementOf(EnumSet.copyOf(OrderStatus.ACTIVE)));
        Map<UUID, Restaurant> rs = restaurantsById(mine);
        return list.stream().map(o -> view(o, rs.get(o.getRestaurantId()), user, false)).toList();
    }

    /**
     * Moves an order to a new status. Checks, in order: the caller may see the
     * order; their role may perform this kind of move; the state machine
     * allows it from the current status. The change, its audit row and its
     * outbox event commit together; @Version on Order rejects a concurrent
     * transition that read the same old status.
     */
    @Transactional
    public OrderView transition(UUID orderId, OrderStatus target, CurrentUser user) {
        Order order = orders.findById(orderId).orElseThrow(() -> ApiException.notFound("Order"));
        Restaurant r = restaurants.findById(order.getRestaurantId()).orElseThrow();
        if (!canSee(order, r, user)) throw ApiException.notFound("Order");
        if (!allowedFor(user, order, r).contains(target)) {
            if (!order.getStatus().canMoveTo(target)) {
                throw ApiException.conflict("invalid_transition",
                        "An order that is " + order.getStatus() + " cannot become " + target + ".");
            }
            throw ApiException.forbidden("You cannot move this order to " + target + ".");
        }
        OrderStatus from = order.getStatus();
        order.moveTo(target, clock.instant());
        orders.saveAndFlush(order);
        history.save(new OrderStatusChange(order.getId(), from, target, user.id(), clock.instant()));
        if (target == OrderStatus.REJECTED || target == OrderStatus.CANCELLED) {
            payments.refund(order.getPaymentReference());
        }
        outbox.append(outbox.newEvent(OrderEvent.STATUS_CHANGED, order.getId(), order.getRestaurantId(),
                order.getCustomerId(), target.name(), from.name(), order.getTotal()));
        return view(order, r, user, true);
    }

    // --- helpers ---------------------------------------------------------

    private static boolean isOwner(Restaurant r, CurrentUser user) {
        return user.role() == Role.OWNER && r.getOwnerId().equals(user.id());
    }

    private static boolean canSee(Order o, Restaurant r, CurrentUser user) {
        return user.isAdmin() || o.getCustomerId().equals(user.id()) || isOwner(r, user);
    }

    /** Transitions this caller may perform now = state machine ∩ role permissions. */
    static Set<OrderStatus> allowedFor(CurrentUser user, Order o, Restaurant r) {
        Set<OrderStatus> allowed = EnumSet.noneOf(OrderStatus.class);
        allowed.addAll(o.getStatus().next());
        if (user.isAdmin()) return allowed;
        Set<OrderStatus> byRole = EnumSet.noneOf(OrderStatus.class);
        if (isOwner(r, user)) byRole.addAll(RESTAURANT_MOVES);
        if (o.getCustomerId().equals(user.id())) byRole.addAll(CUSTOMER_MOVES);
        allowed.retainAll(byRole);
        return allowed;
    }

    private Map<UUID, Restaurant> restaurantsById(Collection<UUID> ids) {
        return restaurants.findAllById(ids).stream().collect(Collectors.toMap(Restaurant::getId, Function.identity()));
    }

    OrderView view(Order o, Restaurant r, CurrentUser user, boolean withHistory) {
        List<StatusStep> steps = withHistory
                ? history.findByOrderIdOrderById(o.getId()).stream()
                        .map(h -> new StatusStep(h.getToStatus(), h.getChangedAt())).toList()
                : List.of();
        List<ItemView> items = o.getItems().stream()
                .map(i -> new ItemView(i.getMenuItemId(), i.getName(), i.getUnitPrice(), i.getQuantity(), i.getLineTotal()))
                .toList();
        boolean reviewed = o.getStatus() == OrderStatus.COMPLETED && reviews.existsByOrderId(o.getId());
        return new OrderView(o.getId(), new RestaurantRef(r.getId(), r.getSlug(), r.getName()), o.getCustomerId(),
                o.getStatus(), items, o.getSubtotal(), o.getDeliveryFee(), o.getTax(), o.getTotal(),
                o.getDeliveryAddress(), o.getNote(), o.getCreatedAt(), o.getUpdatedAt(), steps,
                List.copyOf(allowedFor(user, o, r)), reviewed);
    }
}
