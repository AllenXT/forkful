package dev.forkful.order;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Payment provider port. The demo uses {@link MockPaymentGateway}; a Stripe
 * implementation would plug in here without touching checkout logic.
 * Implementations must be idempotent per {@code idempotencyKey}, as real
 * providers are: retrying a charge with the same key never charges twice.
 */
public interface PaymentGateway {
    String charge(UUID customerId, String idempotencyKey, BigDecimal amount, String paymentToken);

    void refund(String paymentReference);

    class PaymentDeclinedException extends RuntimeException {
        public PaymentDeclinedException(String message) {
            super(message);
        }
    }
}
