package dev.forkful.common;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Money is BigDecimal with 2 decimals, never double: 0.1 + 0.2 must be 0.30,
 * not 0.30000000000000004. Banker's rounding avoids a systematic bias when
 * many half-cent amounts are rounded.
 */
public final class Money {
    public static final BigDecimal ZERO = scale(BigDecimal.ZERO);

    private Money() {}

    public static BigDecimal scale(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.HALF_EVEN);
    }

    public static BigDecimal times(BigDecimal unit, int quantity) {
        return scale(unit.multiply(BigDecimal.valueOf(quantity)));
    }
}
