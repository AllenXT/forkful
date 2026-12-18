package dev.forkful.restaurant;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public final class RestaurantDtos {
    private RestaurantDtos() {}

    public record RestaurantSummary(UUID id, String slug, String name, String cuisine, String description,
            String imageUrl, boolean open, int prepMinutes, BigDecimal deliveryFee, BigDecimal rating, int ratingCount) {
        public static RestaurantSummary of(Restaurant r) {
            return new RestaurantSummary(r.getId(), r.getSlug(), r.getName(), r.getCuisine(), r.getDescription(),
                    r.getImageUrl(), r.isOpen(), r.getPrepMinutes(), r.getDeliveryFee(), r.rating(), r.getRatingCount());
        }
    }

    public record MenuItemView(UUID id, String category, String name, String description, BigDecimal price,
            String imageUrl, boolean available) {
        public static MenuItemView of(MenuItem m) {
            return new MenuItemView(m.getId(), m.getCategory(), m.getName(), m.getDescription(), m.getPrice(),
                    m.getImageUrl(), m.isAvailable());
        }
    }

    public record MenuSection(String category, List<MenuItemView> items) {}

    /** What a restaurant page needs in one response; cached in Redis. */
    public record RestaurantDetail(RestaurantSummary restaurant, String address, List<MenuSection> menu) {}

    public record MenuItemRequest(
            @NotBlank @Size(max = 40) String category,
            @NotBlank @Size(max = 80) String name,
            @Size(max = 500) String description,
            @NotNull @DecimalMin("0.00") @Digits(integer = 6, fraction = 2) BigDecimal price,
            @Size(max = 500) String imageUrl,
            boolean available) {}

    public record RestaurantUpdate(Boolean open, @Min(5) @Max(180) Integer prepMinutes,
            @Size(max = 500) String description) {}
}
