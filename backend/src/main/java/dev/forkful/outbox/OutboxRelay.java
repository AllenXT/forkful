package dev.forkful.outbox;

import dev.forkful.config.ForkfulProperties;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Polls the outbox and publishes pending events to Kafka. A row is marked
 * published only after Kafka acknowledged it; if Kafka is down the
 * transaction rolls back and the batch is retried on the next poll. This
 * gives at-least-once delivery, so consumers must tolerate duplicates.
 */
@Component
public class OutboxRelay {
    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);
    private static final int BATCH = 100;

    private final OutboxRepository outbox;
    private final KafkaTemplate<String, String> kafka;
    private final String topic;
    private final Clock clock;

    public OutboxRelay(OutboxRepository outbox, KafkaTemplate<String, String> kafka, ForkfulProperties props, Clock clock) {
        this.outbox = outbox;
        this.kafka = kafka;
        this.topic = props.kafka().orderEventsTopic();
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${forkful.outbox.poll-interval}")
    @Transactional
    public void publishPending() {
        List<OutboxEvent> batch = outbox.lockNextBatch(BATCH);
        for (OutboxEvent event : batch) {
            try {
                kafka.send(topic, event.getAggregateId().toString(), event.getPayload()).get(5, TimeUnit.SECONDS);
            } catch (Exception e) {
                // Leave this and later rows unpublished; ordering per order is preserved.
                log.warn("Kafka publish failed, will retry: {}", e.getMessage());
                throw new IllegalStateException("outbox publish failed", e);
            }
            event.markPublished(clock.instant());
        }
    }

    /** Published events are only kept for a while, for debugging. */
    @Scheduled(cron = "0 0 * * * *")
    @Transactional
    public void cleanUp() {
        int n = outbox.deletePublishedBefore(clock.instant().minus(Duration.ofDays(7)));
        if (n > 0) log.info("Deleted {} old outbox events", n);
    }
}
