package dev.forkful.config;

import java.math.BigDecimal;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Typed view of the {@code forkful.*} settings in application.yml. */
@ConfigurationProperties("forkful")
public record ForkfulProperties(
        Jwt jwt, boolean cookieSecure, BigDecimal taxRate, Kafka kafka, Outbox outbox) {

    public record Jwt(String secret, Duration accessTokenTtl, Duration refreshTokenTtl) {}

    public record Kafka(String orderEventsTopic) {}

    public record Outbox(Duration pollInterval) {}
}
