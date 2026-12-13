package freshmart;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Domain entity representing a grocery product in FreshMart.
 * Automatically maintains stock status from available quantity using a documented threshold.
 */
public class E204866Product {

    /**
     * Products with stock quantity between 1 and LOW_STOCK_THRESHOLD (inclusive)
     * are classified as LOW_STOCK. Quantity 0 is OUT_OF_STOCK.
     */
    public static final int LOW_STOCK_THRESHOLD = 10;

    public enum Category {
        VEGETABLES("Vegetables"),
        FRUITS("Fruits"),
        DAIRY("Dairy"),
        HOUSEHOLD_ESSENTIALS("Household Essentials");

        private final String displayName;

        Category(String displayName) {
            this.displayName = displayName;
        }

        public String getDisplayName() {
            return displayName;
        }

        @Override
        public String toString() {
            return displayName;
        }
    }

    public enum StockStatus {
        IN_STOCK("In Stock"),
        LOW_STOCK("Low Stock"),
        OUT_OF_STOCK("Out of Stock");

        private final String displayName;

        StockStatus(String displayName) {
            this.displayName = displayName;
        }

        public String getDisplayName() {
            return displayName;
        }

        @Override
        public String toString() {
            return displayName;
        }
    }

    private String productId;
    private String name;
    private Category category;
    private BigDecimal unitPrice;
    private int stockQuantity;
    private StockStatus stockStatus;

    /** No-arg constructor for Gson deserialization. */
    protected E204866Product() {
    }

    public E204866Product(String productId, String name, Category category,
                          BigDecimal unitPrice, int stockQuantity) {
        setProductId(productId);
        setName(name);
        setCategory(category);
        setUnitPrice(unitPrice);
        setStockQuantity(stockQuantity);
    }

    public String getProductId() {
        return productId;
    }

    public void setProductId(String productId) {
        if (productId == null || productId.trim().isEmpty()) {
            throw new IllegalArgumentException("Product ID is required.");
        }
        this.productId = productId.trim().toUpperCase();
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        if (name == null || name.trim().isEmpty()) {
            throw new IllegalArgumentException("Product name is required.");
        }
        this.name = name.trim();
    }

    public Category getCategory() {
        return category;
    }

    public void setCategory(Category category) {
        if (category == null) {
            throw new IllegalArgumentException("Product category is required.");
        }
        this.category = category;
    }

    public BigDecimal getUnitPrice() {
        return unitPrice;
    }

    public void setUnitPrice(BigDecimal unitPrice) {
        if (unitPrice == null || unitPrice.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Unit price must be greater than LKR 0.00.");
        }
        this.unitPrice = unitPrice.setScale(2, RoundingMode.HALF_UP);
    }

    public int getStockQuantity() {
        return stockQuantity;
    }

    public void setStockQuantity(int stockQuantity) {
        if (stockQuantity < 0) {
            throw new IllegalArgumentException("Stock quantity cannot be negative.");
        }
        this.stockQuantity = stockQuantity;
        recalculateStockStatus();
    }

    public StockStatus getStockStatus() {
        if (stockStatus == null) {
            recalculateStockStatus();
        }
        return stockStatus;
    }

    public void setStockStatus(StockStatus stockStatus) {
        if (stockStatus == null) {
            recalculateStockStatus();
        } else {
            this.stockStatus = stockStatus;
        }
    }

    /**
     * Automatically calculates stock status from available quantity.
     */
    public void recalculateStockStatus() {
        if (this.stockQuantity <= 0) {
            this.stockStatus = StockStatus.OUT_OF_STOCK;
        } else if (this.stockQuantity <= LOW_STOCK_THRESHOLD) {
            this.stockStatus = StockStatus.LOW_STOCK;
        } else {
            this.stockStatus = StockStatus.IN_STOCK;
        }
    }

    public boolean isAvailableForPurchase() {
        return stockQuantity > 0 && getStockStatus() != StockStatus.OUT_OF_STOCK;
    }

    public void reduceStock(int quantity) {
        if (quantity <= 0) {
            throw new IllegalArgumentException("Quantity to reduce must be positive.");
        }
        if (quantity > this.stockQuantity) {
            throw new IllegalStateException("Insufficient stock for " + name + ". Available: " + stockQuantity);
        }
        setStockQuantity(this.stockQuantity - quantity);
    }

    public void restoreStock(int quantity) {
        if (quantity <= 0) {
            throw new IllegalArgumentException("Quantity to restore must be positive.");
        }
        setStockQuantity(this.stockQuantity + quantity);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof E204866Product)) return false;
        E204866Product that = (E204866Product) o;
        return Objects.equals(productId, that.productId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(productId);
    }

    @Override
    public String toString() {
        return productId + " - " + name + " (" + category + ") - LKR " + unitPrice;
    }

    // ==================== STRATEGY PATTERN: PRICING STRATEGY ====================

    /**
     * Strategy Pattern: Defines category-specific pricing rules including
     * delivery fee, minimum order value, discount rate (for orders > LKR 10,000),
     * and tax rate.
     */
    public interface PricingStrategy {

        BigDecimal DISCOUNT_THRESHOLD = new BigDecimal("10000.00");

        Category getCategory();

        BigDecimal getDeliveryFee();

        BigDecimal getMinimumOrderValue();

        BigDecimal getDiscountRate();

        BigDecimal getTaxRate();

        static PricingStrategy forCategory(Category category) {
            if (category == null) {
                throw new IllegalArgumentException("Category cannot be null.");
            }
            switch (category) {
                case VEGETABLES:
                    return new VegetablesPricingStrategy();
                case FRUITS:
                    return new FruitsPricingStrategy();
                case DAIRY:
                    return new DairyPricingStrategy();
                case HOUSEHOLD_ESSENTIALS:
                    return new HouseholdPricingStrategy();
                default:
                    throw new IllegalArgumentException("Unsupported category: " + category);
            }
        }

        static PricingStrategy resolveForItems(List<E204866DeliveryOrder.OrderItem> items) {
            if (items == null || items.isEmpty()) {
                throw new IllegalArgumentException("Cannot resolve pricing strategy for an empty item list.");
            }
            Map<Category, BigDecimal> totalsByCategory = new EnumMap<>(Category.class);
            for (E204866DeliveryOrder.OrderItem item : items) {
                totalsByCategory.merge(item.getCategory(), item.getLineTotal(), BigDecimal::add);
            }

            // Select the category with the highest subtotal; break ties by choosing the higher fee/tier
            Category dominant = null;
            BigDecimal maxTotal = BigDecimal.valueOf(-1);
            for (Map.Entry<Category, BigDecimal> entry : totalsByCategory.entrySet()) {
                int cmp = entry.getValue().compareTo(maxTotal);
                if (cmp > 0 || (cmp == 0 && dominant != null
                        && entry.getKey().ordinal() > dominant.ordinal())) {
                    maxTotal = entry.getValue();
                    dominant = entry.getKey();
                }
            }
            return forCategory(dominant);
        }
    }

    /** Vegetables: Delivery LKR 300, Min LKR 2,000, Discount 5%, Tax 5%. */
    public static class VegetablesPricingStrategy implements PricingStrategy {
        private static final BigDecimal DELIVERY_FEE = new BigDecimal("300.00");
        private static final BigDecimal MIN_ORDER = new BigDecimal("2000.00");
        private static final BigDecimal DISCOUNT_RATE = new BigDecimal("0.05");
        private static final BigDecimal TAX_RATE = new BigDecimal("0.05");

        @Override public Category getCategory() { return Category.VEGETABLES; }
        @Override public BigDecimal getDeliveryFee() { return DELIVERY_FEE; }
        @Override public BigDecimal getMinimumOrderValue() { return MIN_ORDER; }
        @Override public BigDecimal getDiscountRate() { return DISCOUNT_RATE; }
        @Override public BigDecimal getTaxRate() { return TAX_RATE; }
    }

    /** Fruits: Delivery LKR 350, Min LKR 2,500, Discount 5%, Tax 5%. */
    public static class FruitsPricingStrategy implements PricingStrategy {
        private static final BigDecimal DELIVERY_FEE = new BigDecimal("350.00");
        private static final BigDecimal MIN_ORDER = new BigDecimal("2500.00");
        private static final BigDecimal DISCOUNT_RATE = new BigDecimal("0.05");
        private static final BigDecimal TAX_RATE = new BigDecimal("0.05");

        @Override public Category getCategory() { return Category.FRUITS; }
        @Override public BigDecimal getDeliveryFee() { return DELIVERY_FEE; }
        @Override public BigDecimal getMinimumOrderValue() { return MIN_ORDER; }
        @Override public BigDecimal getDiscountRate() { return DISCOUNT_RATE; }
        @Override public BigDecimal getTaxRate() { return TAX_RATE; }
    }

    /** Dairy: Delivery LKR 400, Min LKR 3,000, Discount 8%, Tax 8%. */
    public static class DairyPricingStrategy implements PricingStrategy {
        private static final BigDecimal DELIVERY_FEE = new BigDecimal("400.00");
        private static final BigDecimal MIN_ORDER = new BigDecimal("3000.00");
        private static final BigDecimal DISCOUNT_RATE = new BigDecimal("0.08");
        private static final BigDecimal TAX_RATE = new BigDecimal("0.08");

        @Override public Category getCategory() { return Category.DAIRY; }
        @Override public BigDecimal getDeliveryFee() { return DELIVERY_FEE; }
        @Override public BigDecimal getMinimumOrderValue() { return MIN_ORDER; }
        @Override public BigDecimal getDiscountRate() { return DISCOUNT_RATE; }
        @Override public BigDecimal getTaxRate() { return TAX_RATE; }
    }

    /** Household Essentials: Delivery LKR 500, Min LKR 4,000, Discount 10%, Tax 10%. */
    public static class HouseholdPricingStrategy implements PricingStrategy {
        private static final BigDecimal DELIVERY_FEE = new BigDecimal("500.00");
        private static final BigDecimal MIN_ORDER = new BigDecimal("4000.00");
        private static final BigDecimal DISCOUNT_RATE = new BigDecimal("0.10");
        private static final BigDecimal TAX_RATE = new BigDecimal("0.10");

        @Override public Category getCategory() { return Category.HOUSEHOLD_ESSENTIALS; }
        @Override public BigDecimal getDeliveryFee() { return DELIVERY_FEE; }
        @Override public BigDecimal getMinimumOrderValue() { return MIN_ORDER; }
        @Override public BigDecimal getDiscountRate() { return DISCOUNT_RATE; }
        @Override public BigDecimal getTaxRate() { return TAX_RATE; }
    }
}
