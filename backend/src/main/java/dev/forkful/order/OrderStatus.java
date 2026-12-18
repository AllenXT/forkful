package dev.forkful.order;

import java.util.EnumSet;
import java.util.Set;

/**
 * The order lifecycle as an explicit state machine. Any transition not listed
 * here is rejected, so an order can never go from COMPLETED back to
 * PREPARING, or be cancelled after the kitchen accepted it.
 *
 * <pre>
 * PLACED ──accept──▶ ACCEPTED ──▶ PREPARING ──▶ READY ──▶ COMPLETED
 *   │ reject (restaurant)
 *   ▼               PLACED ──cancel (customer)──▶ CANCELLED
 * REJECTED
 * </pre>
 */
public enum OrderStatus {
    PLACED,
    ACCEPTED,
    PREPARING,
    READY,
    COMPLETED,
    REJECTED,
    CANCELLED;

    public Set<OrderStatus> next() {
        return switch (this) {
            case PLACED -> EnumSet.of(ACCEPTED, REJECTED, CANCELLED);
            case ACCEPTED -> EnumSet.of(PREPARING);
            case PREPARING -> EnumSet.of(READY);
            case READY -> EnumSet.of(COMPLETED);
            case COMPLETED, REJECTED, CANCELLED -> EnumSet.noneOf(OrderStatus.class);
        };
    }

    public boolean canMoveTo(OrderStatus target) {
        return next().contains(target);
    }

    public boolean isTerminal() {
        return next().isEmpty();
    }

    /** Statuses the kitchen still has to act on. */
    public static final Set<OrderStatus> ACTIVE = EnumSet.of(PLACED, ACCEPTED, PREPARING, READY);
}
