package dev.forkful.realtime;

import dev.forkful.outbox.OrderEvent;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Two consumers of the same topic, showing the two Kafka delivery modes:
 * <ul>
 *   <li>{@link #pushToBrowsers}: a consumer group unique to this instance
 *       ("broadcast"), because every instance must see every event to reach
 *       the WebSocket sessions it happens to hold.</li>
 *   <li>{@link #recordMetrics}: one shared group ("work queue"), so each
 *       event is counted once across all instances.</li>
 * </ul>
 */
@Component
public class OrderEventListeners {
    private static final Logger log = LoggerFactory.getLogger(OrderEventListeners.class);

    private final SimpMessagingTemplate messaging;
    private final JsonMapper json;
    private final MeterRegistry metrics;

    public OrderEventListeners(SimpMessagingTemplate messaging, JsonMapper json, MeterRegistry metrics) {
        this.messaging = messaging;
        this.json = json;
        this.metrics = metrics;
    }

    @KafkaListener(topics = "${forkful.kafka.order-events-topic}", groupId = "forkful-realtime-${random.uuid}")
    public void pushToBrowsers(String payload) {
        OrderEvent event = json.readValue(payload, OrderEvent.class);
        messaging.convertAndSend("/topic/restaurants/" + event.restaurantId() + "/orders", event);
        messaging.convertAndSendToUser(event.customerId().toString(), "/queue/orders", event);
        log.debug("Pushed {} for order {}", event.type(), event.orderId());
    }

    @KafkaListener(topics = "${forkful.kafka.order-events-topic}", groupId = "forkful-metrics")
    public void recordMetrics(String payload) {
        OrderEvent event = json.readValue(payload, OrderEvent.class);
        metrics.counter("forkful.order.events", "type", event.type(), "status", event.status()).increment();
    }
}
