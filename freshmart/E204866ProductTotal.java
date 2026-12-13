package freshmart;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Decorator Pattern: Concrete base component representing the raw product total.
 */
public class E204866ProductTotal implements E204866Invoice.BillComponent {

    private final BigDecimal productTotal;

    public E204866ProductTotal(BigDecimal productTotal) {
        if (productTotal == null || productTotal.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Product total must be non-negative.");
        }
        this.productTotal = productTotal.setScale(2, RoundingMode.HALF_UP);
    }

    @Override
    public BigDecimal getAmount() {
        return productTotal;
    }

    @Override
    public BigDecimal getProductTotal() {
        return productTotal;
    }

    @Override
    public BigDecimal getDiscount() {
        return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    }

    @Override
    public BigDecimal getDeliveryFee() {
        return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    }

    @Override
    public BigDecimal getTax() {
        return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    }

    @Override
    public String getBreakdown() {
        return String.format("Product Total: LKR %,.2f", productTotal);
    }
}
