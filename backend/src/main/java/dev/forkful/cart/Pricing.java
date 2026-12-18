package dev.forkful.cart;

import dev.forkful.common.Money;
import dev.forkful.config.ForkfulProperties;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * The single place that turns items into money. Prices always come from the
 * current menu in the database, never from the client.
 */
@Component
public class Pricing {
    private final BigDecimal taxRate;

    public Pricing(ForkfulProperties props) {
        this.taxRate = props.taxRate();
    }

    public record Line(UUID menuItemId, String name, BigDecimal unitPrice, int quantity, BigDecimal lineTotal,
            boolean available) {}

    public record Quote(List<Line> lines, BigDecimal subtotal, BigDecimal deliveryFee, BigDecimal tax, BigDecimal total) {}

    public static Line line(UUID id, String name, BigDecimal unitPrice, int quantity, boolean available) {
        return new Line(id, name, Money.scale(unitPrice), quantity, Money.times(unitPrice, quantity), available);
    }

    public Quote quote(List<Line> lines, BigDecimal deliveryFee) {
        BigDecimal subtotal = Money.scale(lines.stream().map(Line::lineTotal).reduce(BigDecimal.ZERO, BigDecimal::add));
        BigDecimal fee = lines.isEmpty() ? Money.ZERO : Money.scale(deliveryFee);
        BigDecimal tax = Money.scale(subtotal.multiply(taxRate));
        return new Quote(lines, subtotal, fee, tax, Money.scale(subtotal.add(fee).add(tax)));
    }
}
