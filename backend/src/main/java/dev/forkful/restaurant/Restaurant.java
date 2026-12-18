package dev.forkful.restaurant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.UuidGenerator;

@Entity
@Table(name = "restaurants")
public class Restaurant {
    @Id
    @GeneratedValue
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    @Column(nullable = false, unique = true)
    private String slug;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String cuisine;

    @Column(nullable = false)
    private String description = "";

    @Column(nullable = false)
    private String address;

    @Column(name = "image_url")
    private String imageUrl;

    @Column(name = "is_open", nullable = false)
    private boolean open = true;

    @Column(name = "prep_minutes", nullable = false)
    private int prepMinutes = 20;

    @Column(name = "delivery_fee", nullable = false)
    private BigDecimal deliveryFee = BigDecimal.ZERO;

    @Column(name = "rating_sum", nullable = false)
    private int ratingSum;

    @Column(name = "rating_count", nullable = false)
    private int ratingCount;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected Restaurant() {}

    public Restaurant(UUID ownerId, String slug, String name, String cuisine, String description,
            String address, int prepMinutes, BigDecimal deliveryFee) {
        this.ownerId = ownerId;
        this.slug = slug;
        this.name = name;
        this.cuisine = cuisine;
        this.description = description;
        this.address = address;
        this.prepMinutes = prepMinutes;
        this.deliveryFee = deliveryFee;
    }

    /** Average rating rounded to one decimal, or null when unrated. */
    public BigDecimal rating() {
        if (ratingCount == 0) return null;
        return BigDecimal.valueOf(ratingSum).divide(BigDecimal.valueOf(ratingCount), 1, RoundingMode.HALF_UP);
    }

    public UUID getId() { return id; }
    public UUID getOwnerId() { return ownerId; }
    public String getSlug() { return slug; }
    public String getName() { return name; }
    public String getCuisine() { return cuisine; }
    public String getDescription() { return description; }
    public String getAddress() { return address; }
    public String getImageUrl() { return imageUrl; }
    public boolean isOpen() { return open; }
    public int getPrepMinutes() { return prepMinutes; }
    public BigDecimal getDeliveryFee() { return deliveryFee; }
    public int getRatingCount() { return ratingCount; }

    public void setOpen(boolean open) { this.open = open; }
    public void setPrepMinutes(int prepMinutes) { this.prepMinutes = prepMinutes; }
    public void setDescription(String description) { this.description = description; }
    public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; }
}
