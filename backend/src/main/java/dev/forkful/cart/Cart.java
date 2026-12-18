package dev.forkful.cart;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * One cart per customer, holding items from a single restaurant.
 * {@code @Version} makes every write check that nobody changed the cart since
 * it was read (optimistic locking); a stale write fails instead of silently
 * overwriting another request's change.
 */
@Entity
@Table(name = "carts")
public class Cart {
    @Id
    private UUID id;

    @Column(name = "customer_id", nullable = false, unique = true)
    private UUID customerId;

    @Column(name = "restaurant_id")
    private UUID restaurantId;

    @Version
    private long version;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    /** menu item id -> quantity */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "cart_items", joinColumns = @JoinColumn(name = "cart_id"))
    @MapKeyColumn(name = "menu_item_id")
    @Column(name = "quantity")
    private Map<UUID, Integer> items = new LinkedHashMap<>();

    protected Cart() {}

    public Cart(UUID customerId) {
        this.id = UUID.randomUUID();
        this.customerId = customerId;
    }

    public UUID getId() { return id; }
    public UUID getCustomerId() { return customerId; }
    public UUID getRestaurantId() { return restaurantId; }
    public long getVersion() { return version; }
    public Map<UUID, Integer> getItems() { return items; }
    public boolean isEmpty() { return items.isEmpty(); }

    public void setQuantity(UUID restaurantId, UUID menuItemId, int quantity) {
        if (quantity <= 0) {
            items.remove(menuItemId);
        } else {
            items.put(menuItemId, quantity);
        }
        this.restaurantId = items.isEmpty() ? null : restaurantId;
        touch();
    }

    public void clear() {
        items.clear();
        restaurantId = null;
        touch();
    }

    private void touch() {
        updatedAt = Instant.now();
    }
}
