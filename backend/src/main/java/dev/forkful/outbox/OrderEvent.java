package dev.forkful.outbox;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Published to Kafka for every order change. Keyed by order id, so all events
 * of one order land in the same partition and are consumed in order.
 * {@code eventId} lets consumers drop duplicates (delivery is at-least-once).
 */
public record OrderEvent(
        UUID eventId,
        String type,
        UUID orderId,
        UUID restaurantId,
        UUID customerId,
        String status,
        String previousStatus,
        BigDecimal total,
        Instant occurredAt) {

    public static final String PLACED = "OrderPlaced";
    public static final String STATUS_CHANGED = "OrderStatusChanged";
}
