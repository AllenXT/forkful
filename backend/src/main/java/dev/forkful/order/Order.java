package dev.forkful.order;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "orders")
public class Order {
    @Id
    private UUID id;

    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @Column(name = "restaurant_id", nullable = false)
    private UUID restaurantId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OrderStatus status;

    @Column(nullable = false) private BigDecimal subtotal;
    @Column(name = "delivery_fee", nullable = false) private BigDecimal deliveryFee;
    @Column(nullable = false) private BigDecimal tax;
    @Column(nullable = false) private BigDecimal total;

    @Column(name = "payment_reference", nullable = false)
    private String paymentReference;

    @Column(name = "idempotency_key", nullable = false)
    private String idempotencyKey;

    @Column(name = "delivery_address", nullable = false)
    private String deliveryAddress;

    private String note;

    /** Two staff members clicking "accept" and "reject" at once: one wins, one gets 409. */
    @Version
    private long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
    @JoinColumn(name = "order_id", nullable = false)
    @OrderBy("name")
    private List<OrderItem> items = new ArrayList<>();

    protected Order() {}

    public Order(UUID id, UUID customerId, UUID restaurantId, BigDecimal subtotal, BigDecimal deliveryFee,
            BigDecimal tax, BigDecimal total, String paymentReference, String idempotencyKey,
            String deliveryAddress, String note, Instant now) {
        this.id = id;
        this.customerId = customerId;
        this.restaurantId = restaurantId;
        this.status = OrderStatus.PLACED;
        this.subtotal = subtotal;
        this.deliveryFee = deliveryFee;
        this.tax = tax;
        this.total = total;
        this.paymentReference = paymentReference;
        this.idempotencyKey = idempotencyKey;
        this.deliveryAddress = deliveryAddress;
        this.note = note;
        this.createdAt = now;
        this.updatedAt = now;
    }

    void moveTo(OrderStatus target, Instant now) {
        this.status = target;
        this.updatedAt = now;
    }

    public UUID getId() { return id; }
    public UUID getCustomerId() { return customerId; }
    public UUID getRestaurantId() { return restaurantId; }
    public OrderStatus getStatus() { return status; }
    public BigDecimal getSubtotal() { return subtotal; }
    public BigDecimal getDeliveryFee() { return deliveryFee; }
    public BigDecimal getTax() { return tax; }
    public BigDecimal getTotal() { return total; }
    public String getPaymentReference() { return paymentReference; }
    public String getDeliveryAddress() { return deliveryAddress; }
    public String getNote() { return note; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public List<OrderItem> getItems() { return items; }
}
