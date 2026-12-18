package dev.forkful.order;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class OrderDtos {
    private OrderDtos() {}

    public record CheckoutRequest(
            @NotBlank @Size(max = 200) String deliveryAddress,
            @Size(max = 300) String note,
            /** Card token from the payment form; "tok_declined" simulates a declined card. */
            @NotBlank @Size(max = 100) String paymentToken) {}

    public record TransitionRequest(@NotNull OrderStatus status) {}

    public record ItemView(UUID menuItemId, String name, BigDecimal unitPrice, int quantity, BigDecimal lineTotal) {}

    public record StatusStep(OrderStatus status, Instant at) {}

    public record RestaurantRef(UUID id, String slug, String name) {}

    public record OrderView(UUID id, RestaurantRef restaurant, UUID customerId, OrderStatus status,
            List<ItemView> items, BigDecimal subtotal, BigDecimal deliveryFee, BigDecimal tax, BigDecimal total,
            String deliveryAddress, String note, Instant createdAt, Instant updatedAt,
            List<StatusStep> history, List<OrderStatus> allowedTransitions, boolean reviewed) {}
}
