package dev.forkful.order;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * In-memory stand-in for a card processor. Token {@code tok_declined}
 * simulates a declined card; anything else is approved. Charges are keyed by
 * (customer, idempotency key), so a retried checkout gets the same reference.
 */
@Component
public class MockPaymentGateway implements PaymentGateway {
    private static final Logger log = LoggerFactory.getLogger(MockPaymentGateway.class);
    public static final String DECLINED_TOKEN = "tok_declined";

    private final Map<String, String> charges = new ConcurrentHashMap<>();
    private final Set<String> refunds = ConcurrentHashMap.newKeySet();

    @Override
    public String charge(UUID customerId, String idempotencyKey, BigDecimal amount, String paymentToken) {
        if (DECLINED_TOKEN.equals(paymentToken)) throw new PaymentDeclinedException("Your card was declined.");
        String key = customerId + ":" + idempotencyKey;
        return charges.computeIfAbsent(key, k -> {
            String ref = "pay_" + UUID.nameUUIDFromBytes(k.getBytes(StandardCharsets.UTF_8)).toString().replace("-", "").substring(0, 20);
            log.info("Charged {} ({})", amount, ref);
            return ref;
        });
    }

    @Override
    public void refund(String paymentReference) {
        if (refunds.add(paymentReference)) log.info("Refunded {}", paymentReference);
    }

    public boolean wasRefunded(String paymentReference) {
        return refunds.contains(paymentReference);
    }
}
