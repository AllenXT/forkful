package dev.forkful.cart;

import dev.forkful.cart.Pricing.Line;
import dev.forkful.cart.Pricing.Quote;
import dev.forkful.common.ApiException;
import dev.forkful.restaurant.MenuItem;
import dev.forkful.restaurant.MenuItemRepository;
import dev.forkful.restaurant.Restaurant;
import dev.forkful.restaurant.RestaurantRepository;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class CartService {
    private static final int MAX_ATTEMPTS = 3;

    private final CartRepository carts;
    private final MenuItemRepository menuItems;
    private final RestaurantRepository restaurants;
    private final Pricing pricing;
    private final TransactionTemplate tx;
    private final TransactionTemplate readTx;

    public CartService(CartRepository carts, MenuItemRepository menuItems, RestaurantRepository restaurants,
            Pricing pricing, PlatformTransactionManager txManager) {
        this.carts = carts;
        this.menuItems = menuItems;
        this.restaurants = restaurants;
        this.pricing = pricing;
        this.tx = new TransactionTemplate(txManager);
        this.readTx = new TransactionTemplate(txManager);
        this.readTx.setReadOnly(true);
    }

    public record CartRestaurant(UUID id, String slug, String name, boolean open) {}

    public record CartView(CartRestaurant restaurant, List<Line> lines, BigDecimal subtotal, BigDecimal deliveryFee,
            BigDecimal tax, BigDecimal total, int itemCount, long version) {}

    /** A priced snapshot of the cart, used by checkout. */
    public record Priced(Cart cart, Restaurant restaurant, Quote quote) {}

    public CartView view(UUID customerId) {
        return readTx.execute(s -> {
            Cart cart = carts.findByCustomerId(customerId).orElse(null);
            if (cart == null || cart.isEmpty()) {
                return new CartView(null, List.of(), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                        BigDecimal.ZERO, 0, cart == null ? 0 : cart.getVersion());
            }
            Priced p = price(cart);
            Restaurant r = p.restaurant();
            Quote q = p.quote();
            int count = cart.getItems().values().stream().mapToInt(Integer::intValue).sum();
            return new CartView(new CartRestaurant(r.getId(), r.getSlug(), r.getName(), r.isOpen()),
                    q.lines(), q.subtotal(), q.deliveryFee(), q.tax(), q.total(), count, cart.getVersion());
        });
    }

    /** Prices the cart against the current menu (must run inside a transaction). */
    public Priced price(Cart cart) {
        Restaurant r = restaurants.findById(cart.getRestaurantId())
                .orElseThrow(() -> ApiException.notFound("Restaurant"));
        Map<UUID, MenuItem> menu = menuItems.findByIdIn(cart.getItems().keySet()).stream()
                .collect(Collectors.toMap(MenuItem::getId, Function.identity()));
        List<Line> lines = cart.getItems().entrySet().stream()
                .filter(e -> menu.containsKey(e.getKey()))
                .map(e -> {
                    MenuItem m = menu.get(e.getKey());
                    return Pricing.line(m.getId(), m.getName(), m.getPrice(), e.getValue(), m.isAvailable());
                })
                .sorted(Comparator.comparing(Line::name))
                .toList();
        return new Priced(cart, r, pricing.quote(lines, r.getDeliveryFee()));
    }

    /**
     * Sets an item's quantity (0 removes it). Setting an absolute quantity is
     * idempotent, so when a concurrent request wins the optimistic-lock race we
     * can safely retry on fresh data instead of failing.
     */
    public CartView setQuantity(UUID customerId, UUID menuItemId, int quantity, boolean replaceOtherRestaurant) {
        if (quantity < 0 || quantity > 99) throw ApiException.unprocessable("invalid_quantity", "Quantity must be 0-99.");
        for (int attempt = 1; ; attempt++) {
            try {
                tx.executeWithoutResult(s -> {
                    MenuItem item = menuItems.findById(menuItemId).orElseThrow(() -> ApiException.notFound("Menu item"));
                    Cart cart = carts.findByCustomerId(customerId).orElseGet(() -> carts.save(new Cart(customerId)));
                    if (quantity > 0 && !item.isAvailable()) {
                        throw ApiException.conflict("item_unavailable", item.getName() + " is not available right now.");
                    }
                    if (!cart.isEmpty() && !item.getRestaurantId().equals(cart.getRestaurantId())) {
                        if (!replaceOtherRestaurant) {
                            throw ApiException.conflict("different_restaurant",
                                    "Your cart has items from another restaurant. Start a new cart?");
                        }
                        cart.clear();
                    }
                    cart.setQuantity(item.getRestaurantId(), menuItemId, quantity);
                    carts.saveAndFlush(cart); // version check happens here
                });
                return view(customerId);
            } catch (ObjectOptimisticLockingFailureException | DataIntegrityViolationException e) {
                // Lost a race (stale version, or a concurrent first-cart insert): retry on fresh data.
                if (attempt >= MAX_ATTEMPTS) throw e;
            }
        }
    }

    public CartView clear(UUID customerId) {
        tx.executeWithoutResult(s -> carts.findByCustomerId(customerId).ifPresent(c -> {
            c.clear();
            carts.saveAndFlush(c);
        }));
        return view(customerId);
    }
}
