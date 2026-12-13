package freshmart;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Builder Pattern: Constructs and validates complex E204866DeliveryOrder instances step by step.
 * Enforces all business rules (authentication, non-empty items, future delivery date,
 * valid time slot, minimum order threshold, and Decorator-based pricing) before building.
 */



public class E204866OrderBuilder {

    private String orderId;
    private String invoiceNumber;
    private E204866Customer customer;
    private final List<E204866DeliveryOrder.OrderItem> items = new ArrayList<>();
    private String deliveryAddress;
    private LocalDate deliveryDate;
    private String deliveryTimeSlot;
    private E204866DeliveryOrder.OrderStatus initialStatus = E204866DeliveryOrder.OrderStatus.PLACED;

    public E204866OrderBuilder setOrderId(String orderId) {
        this.orderId = orderId;
        return this;
    }

    public E204866OrderBuilder setInvoiceNumber(String invoiceNumber) {
        this.invoiceNumber = invoiceNumber;
        return this;
    }

    public E204866OrderBuilder setCustomer(E204866Customer customer) {
        this.customer = customer;
        if (customer != null && (this.deliveryAddress == null || this.deliveryAddress.trim().isEmpty())) {
            this.deliveryAddress = customer.getDeliveryAddress();
        }
        return this;
    }

    public E204866OrderBuilder addItem(E204866Product product, int quantity) {
        if (product == null) {
            throw new IllegalArgumentException("Product cannot be null.");
        }
        if (!product.isAvailableForPurchase()) {
            throw new IllegalStateException("Product '" + product.getName() + "' is Out of Stock.");
        }
        if (quantity <= 0) {
            throw new IllegalArgumentException("Quantity must be at least 1.");
        }
        // Merge duplicate product entries so combined quantity is validated against available stock
        int existingIndex = -1;
        int existingQty = 0;
        for (int i = 0; i < this.items.size(); i++) {
            if (this.items.get(i).getProductId().equals(product.getProductId())) {
                existingIndex = i;
                existingQty = this.items.get(i).getQuantity();
                break;
            }
        }
        int combinedQty = existingQty + quantity;
        if (combinedQty > product.getStockQuantity()) {
            throw new IllegalStateException("Insufficient stock for '" + product.getName()
                    + "'. Requested: " + combinedQty + ", Available: " + product.getStockQuantity());
        }
        E204866DeliveryOrder.OrderItem merged = new E204866DeliveryOrder.OrderItem(
                product.getProductId(),
                product.getName(),
                product.getCategory(),
                product.getUnitPrice(),
                combinedQty
        );
        if (existingIndex >= 0) {
            this.items.set(existingIndex, merged);
        } else {
            this.items.add(merged);
        }
        return this;
    }

    public E204866OrderBuilder addOrderItem(E204866DeliveryOrder.OrderItem item) {
        if (item == null) {
            throw new IllegalArgumentException("Order item cannot be null.");
        }
        this.items.add(item);
        return this;
    }

    public E204866OrderBuilder setDeliveryAddress(String deliveryAddress) {
        this.deliveryAddress = deliveryAddress;
        return this;
    }

    public E204866OrderBuilder setDeliveryDate(LocalDate deliveryDate) {
        this.deliveryDate = deliveryDate;
        return this;
    }

    public E204866OrderBuilder setDeliveryTimeSlot(String deliveryTimeSlot) {
        this.deliveryTimeSlot = deliveryTimeSlot;
        return this;
    }

    public E204866OrderBuilder setInitialStatus(E204866DeliveryOrder.OrderStatus initialStatus) {
        if (initialStatus != null) {
            this.initialStatus = initialStatus;
        }
        return this;
    }

    /**
     * Validates all order constraints and constructs the E204866DeliveryOrder.
     * Throws IllegalStateException / IllegalArgumentException if any rule fails.
     */
    public E204866DeliveryOrder build() {
        if (customer == null) {
            throw new IllegalStateException("Authenticated customer is required to place an order.");
        }
        if (items.isEmpty()) {
            throw new IllegalStateException("Order must contain at least one product.");
        }
        if (deliveryAddress == null || deliveryAddress.trim().isEmpty()) {
            throw new IllegalStateException("Delivery address is required.");
        }
        if (deliveryDate == null) {
            throw new IllegalStateException("Delivery date must be selected.");
        }
        LocalDate today = LocalDate.now();
        if (!deliveryDate.isAfter(today)) {
            throw new IllegalStateException(
                    "Same-day or past delivery is not allowed. Please select a date after " + today + ".");
        }
        if (deliveryTimeSlot == null || deliveryTimeSlot.trim().isEmpty()
                || !Arrays.asList(E204866DeliveryOrder.TIME_SLOTS).contains(deliveryTimeSlot)) {
            throw new IllegalStateException("Please select a valid delivery time slot.");
        }

        BigDecimal productTotal = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        for (E204866DeliveryOrder.OrderItem item : items) {
            productTotal = productTotal.add(item.getLineTotal());
        }

        E204866Product.PricingStrategy strategy = E204866Product.PricingStrategy.resolveForItems(items);
        if (productTotal.compareTo(strategy.getMinimumOrderValue()) < 0) {
            throw new IllegalStateException(String.format(
                    "Minimum order value for %s is LKR %,.2f. Current product total is LKR %,.2f.",
                    strategy.getCategory().getDisplayName(),
                    strategy.getMinimumOrderValue(),
                    productTotal));
        }

        E204866Invoice.BillComponent bill = E204866BillDecorator.buildStandardBill(productTotal, strategy);
        if (bill.getAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalStateException("Calculated payable amount must be positive.");
        }

        String finalOrderId = (orderId == null || orderId.trim().isEmpty())
                ? "ORD-" + System.currentTimeMillis()
                : orderId.trim();
        String finalInvoiceNo = (invoiceNumber == null || invoiceNumber.trim().isEmpty())
                ? "INV-" + finalOrderId.replace("ORD-", "")
                : invoiceNumber.trim();
        String orderTimestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));

        E204866DeliveryOrder order = new E204866DeliveryOrder(
                finalOrderId,
                finalInvoiceNo,
                customer,
                items,
                deliveryAddress.trim(),
                orderTimestamp,
                deliveryDate.toString(),
                deliveryTimeSlot,
                initialStatus,
                strategy.getCategory(),
                bill
        );


        order.addObserver(customer);

        
        return order;
    }
}
