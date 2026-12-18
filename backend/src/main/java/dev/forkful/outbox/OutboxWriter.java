package dev.forkful.outbox;

import java.time.Clock;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * Appends an event to the outbox table inside the caller's transaction.
 *
 * Why not send to Kafka directly? Because "update the database" and "publish
 * to Kafka" cannot be one atomic operation: the commit could succeed and the
 * send fail (event lost), or the send succeed and the commit roll back
 * (phantom event). Writing the event as a row in the same transaction makes
 * both happen or neither; {@link OutboxRelay} publishes it afterwards.
 */
@Component
public class OutboxWriter {
    private final OutboxRepository outbox;
    private final JsonMapper json;
    private final Clock clock;

    public OutboxWriter(OutboxRepository outbox, JsonMapper json, Clock clock) {
        this.outbox = outbox;
        this.json = json;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void append(OrderEvent event) {
        outbox.save(new OutboxEvent(event.eventId(), "Order", event.orderId(), event.type(),
                json.writeValueAsString(event), clock.instant()));
    }

    public OrderEvent newEvent(String type, UUID orderId, UUID restaurantId, UUID customerId,
            String status, String previousStatus, java.math.BigDecimal total) {
        return new OrderEvent(UUID.randomUUID(), type, orderId, restaurantId, customerId, status, previousStatus,
                total, clock.instant());
    }
}
