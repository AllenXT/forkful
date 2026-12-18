package dev.forkful.review;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "reviews")
public class Review {
    @Id private UUID id;
    @Column(name = "order_id", nullable = false, unique = true) private UUID orderId;
    @Column(name = "restaurant_id", nullable = false) private UUID restaurantId;
    @Column(name = "customer_id", nullable = false) private UUID customerId;
    @Column(nullable = false) private int rating;
    @Column(nullable = false) private String comment;
    @Column(name = "created_at", nullable = false) private Instant createdAt;

    protected Review() {}

    public Review(UUID orderId, UUID restaurantId, UUID customerId, int rating, String comment, Instant now) {
        this.id = UUID.randomUUID();
        this.orderId = orderId;
        this.restaurantId = restaurantId;
        this.customerId = customerId;
        this.rating = rating;
        this.comment = comment;
        this.createdAt = now;
    }

    public UUID getId() { return id; }
    public UUID getCustomerId() { return customerId; }
    public int getRating() { return rating; }
    public String getComment() { return comment; }
    public Instant getCreatedAt() { return createdAt; }
}
