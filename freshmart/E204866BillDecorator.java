package freshmart;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Decorator Pattern: Abstract decorator and component interface for modular bill calculation.
 * Provides nested BillComponent, DiscountDecorator, DeliveryFeeDecorator, and TaxDecorator.
 * Required chain: ProductTotal -> DiscountDecorator -> DeliveryFeeDecorator -> TaxDecorator.
 */
public abstract class E204866BillDecorator implements E204866Invoice.BillComponent {

    protected final E204866Invoice.BillComponent wrapped;
    protected final E204866Product.PricingStrategy strategy;

    protected E204866BillDecorator(E204866Invoice.BillComponent wrapped, E204866Product.PricingStrategy strategy) {
        if (wrapped == null) {
            throw new IllegalArgumentException("Wrapped BillComponent cannot be null.");
        }
        if (strategy == null) {
            throw new IllegalArgumentException("PricingStrategy cannot be null.");
        }
        this.wrapped = wrapped;
        this.strategy = strategy;
    }

    @Override
    public BigDecimal getProductTotal() {
        return wrapped.getProductTotal();
    }

    @Override
    public BigDecimal getDiscount() {
        return wrapped.getDiscount();
    }

    @Override
    public BigDecimal getDeliveryFee() {
        return wrapped.getDeliveryFee();
    }

    @Override
    public BigDecimal getTax() {
        return wrapped.getTax();
    }

    /**
     * Builds the standard bill decorator chain for a given product total and pricing strategy.
     */
    public static E204866Invoice.BillComponent buildStandardBill(BigDecimal productTotal,
                                                               E204866Product.PricingStrategy strategy) {
        E204866Invoice.BillComponent base = new E204866ProductTotal(productTotal);
        E204866Invoice.BillComponent discounted = new DiscountDecorator(base, strategy);
        E204866Invoice.BillComponent withDelivery = new DeliveryFeeDecorator(discounted, strategy);
        return new TaxDecorator(withDelivery, strategy);
    }

    /**
     * Applies category-specific discount when product total strictly exceeds LKR 10,000.
     * Exactly LKR 10,000.00 does NOT qualify.
     */
    public static class DiscountDecorator extends E204866BillDecorator {

        public DiscountDecorator(E204866Invoice.BillComponent wrapped, E204866Product.PricingStrategy strategy) {
            super(wrapped, strategy);
        }

        @Override
        public BigDecimal getDiscount() {
            BigDecimal productTotal = wrapped.getProductTotal();
            if (productTotal.compareTo(E204866Product.PricingStrategy.DISCOUNT_THRESHOLD) > 0) {
                return productTotal.multiply(strategy.getDiscountRate())
                        .setScale(2, RoundingMode.HALF_UP);
            }
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }

        @Override
        public BigDecimal getAmount() {
            return wrapped.getAmount().subtract(getDiscount()).setScale(2, RoundingMode.HALF_UP);
        }

        @Override
        public String getBreakdown() {
            BigDecimal discount = getDiscount();
            String ratePct = strategy.getDiscountRate().multiply(new BigDecimal("100"))
                    .stripTrailingZeros().toPlainString() + "%";
            return wrapped.getBreakdown()
                    + String.format("%nDiscount (%s): -LKR %,.2f", ratePct, discount);
        }
    }

    /**
     * Adds the category-specific delivery fee to the running bill total.
     */
    public static class DeliveryFeeDecorator extends E204866BillDecorator {

        public DeliveryFeeDecorator(E204866Invoice.BillComponent wrapped, E204866Product.PricingStrategy strategy) {
            super(wrapped, strategy);
        }

        @Override
        public BigDecimal getDeliveryFee() {
            return strategy.getDeliveryFee().setScale(2, RoundingMode.HALF_UP);
        }

        @Override
        public BigDecimal getAmount() {
            return wrapped.getAmount().add(getDeliveryFee()).setScale(2, RoundingMode.HALF_UP);
        }

        @Override
        public String getBreakdown() {
            return wrapped.getBreakdown()
                    + String.format("%nDelivery Fee (%s): LKR %,.2f",
                    strategy.getCategory().getDisplayName(), getDeliveryFee());
        }
    }

    /**
     * Applies category-specific tax to the discounted product value (productTotal - discount).
     */
    public static class TaxDecorator extends E204866BillDecorator {

        public TaxDecorator(E204866Invoice.BillComponent wrapped, E204866Product.PricingStrategy strategy) {
            super(wrapped, strategy);
        }

        @Override
        public BigDecimal getTax() {
            // Tax is calculated on the discounted product value (before adding the delivery fee)
            BigDecimal taxableProductValue = wrapped.getProductTotal()
                    .subtract(wrapped.getDiscount());
            if (taxableProductValue.compareTo(BigDecimal.ZERO) < 0) {
                taxableProductValue = BigDecimal.ZERO;
            }
            return taxableProductValue.multiply(strategy.getTaxRate())
                    .setScale(2, RoundingMode.HALF_UP);
        }

        @Override
        public BigDecimal getAmount() {
            return wrapped.getAmount().add(getTax()).setScale(2, RoundingMode.HALF_UP);
        }

        @Override
        public String getBreakdown() {
            String ratePct = strategy.getTaxRate().multiply(new BigDecimal("100"))
                    .stripTrailingZeros().toPlainString() + "%";
            return wrapped.getBreakdown()
                    + String.format("%nTax (%s): LKR %,.2f%nFinal Payable Amount: LKR %,.2f",
                    ratePct, getTax(), getAmount());
        }
    }
}
