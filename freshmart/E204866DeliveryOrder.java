package freshmart;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Domain entity representing a FreshMart delivery order.
 * Uses the State pattern (E204866OrderState) for lifecycle transitions
 * and the Observer pattern (E204866OrderObserver) for customer notifications.
 */
public class E204866DeliveryOrder {

    public static final String[] TIME_SLOTS = {
            "8:00 AM - 11:00 AM",
            "11:00 AM - 2:00 PM",
            "2:00 PM - 5:00 PM",
            "5:00 PM - 8:00 PM"
    };

    public enum OrderStatus {
        PLACED("Placed"),
        OUT_FOR_DELIVERY("Out for Delivery"),
        DELIVERED("Delivered"),
        CANCELLED("Cancelled");

        private final String displayName;

        OrderStatus(String displayName) {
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

    /** Immutable snapshot of a product line item inside an order. */
    public static class OrderItem {
        private String productId;
        private String productName;
        private E204866Product.Category category;
        private BigDecimal unitPrice;
        private int quantity;
        private BigDecimal lineTotal;

        protected OrderItem() {
        }

        public OrderItem(String productId, String productName, E204866Product.Category category,
                         BigDecimal unitPrice, int quantity) {
            if (productId == null || productId.trim().isEmpty()) {
                throw new IllegalArgumentException("Product ID is required.");
            }
            if (quantity <= 0) {
                throw new IllegalArgumentException("Quantity must be at least 1.");
            }
            if (unitPrice == null || unitPrice.compareTo(BigDecimal.ZERO) <= 0) {
                throw new IllegalArgumentException("Unit price must be positive.");
            }
            this.productId = productId;
            this.productName = productName;
            this.category = category;
            this.unitPrice = unitPrice.setScale(2, RoundingMode.HALF_UP);
            this.quantity = quantity;
            this.lineTotal = this.unitPrice.multiply(BigDecimal.valueOf(quantity))
                    .setScale(2, RoundingMode.HALF_UP);
        }

        public String getProductId() {
            return productId;
        }

        public String getProductName() {
            return productName;
        }

        public E204866Product.Category getCategory() {
            return category;
        }

        public BigDecimal getUnitPrice() {
            return unitPrice;
        }

        public int getQuantity() {
            return quantity;
        }

        public BigDecimal getLineTotal() {
            return lineTotal;
        }
    }

    /** Timestamped status audit entry. */
    public static class StatusHistoryEntry {
        private String status;
        private String timestamp;
        private String note;

        protected StatusHistoryEntry() {
        }

        public StatusHistoryEntry(String status, String note) {
            this(status, LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")), note);
        }

        public StatusHistoryEntry(String status, String timestamp, String note) {
            this.status = status;
            this.timestamp = timestamp;
            this.note = note;
        }

        public String getStatus() {
            return status;
        }

        public String getTimestamp() {
            return timestamp;
        }

        public String getNote() {
            return note;
        }
    }

    private String orderId;
    private String invoiceNumber;
    private String customerId;
    private String customerName;
    private String customerNic;
    private String customerContact;
    private String customerEmail;
    private List<OrderItem> items = new ArrayList<>();
    private String deliveryAddress;
    private String orderDate;
    private String deliveryDate;
    private String deliveryTimeSlot;
    private OrderStatus status;
    private List<StatusHistoryEntry> statusHistory = new ArrayList<>();

    private E204866Product.Category pricingCategory;
    private BigDecimal productTotal;
    private BigDecimal discount;
    private BigDecimal deliveryFee;
    private BigDecimal tax;
    private BigDecimal finalPayableAmount;
    private boolean stockRestored;

    private transient OrderState state;
    private transient List<OrderObserver> observers;

    /**
     * Observer Pattern: Observer interface notified when an order's status changes.
     */
    public interface OrderObserver {
        void onOrderStatusChanged(E204866DeliveryOrder order, String eventMessage);
    }

    /** Reconstructs a persisted order from text-file fields. */
    static E204866DeliveryOrder fromPersistedFields(
            String orderId, String invoiceNumber, String customerId, String customerName,
            String customerNic, String customerContact, String customerEmail,
            String deliveryAddress, String orderDate, String deliveryDate,
            String deliveryTimeSlot, OrderStatus status,
            E204866Product.Category pricingCategory, BigDecimal productTotal,
            BigDecimal discount, BigDecimal deliveryFee, BigDecimal tax,
            BigDecimal finalPayableAmount, boolean stockRestored,
            List<OrderItem> items, List<StatusHistoryEntry> statusHistory) {
        E204866DeliveryOrder o = new E204866DeliveryOrder();
        o.orderId = orderId;
        o.invoiceNumber = invoiceNumber;
        o.customerId = customerId;
        o.customerName = customerName;
        o.customerNic = customerNic;
        o.customerContact = customerContact;
        o.customerEmail = customerEmail;
        o.deliveryAddress = deliveryAddress;
        o.orderDate = orderDate;
        o.deliveryDate = deliveryDate;
        o.deliveryTimeSlot = deliveryTimeSlot;
        o.status = status;
        o.pricingCategory = pricingCategory;
        o.productTotal = productTotal;
        o.discount = discount;
        o.deliveryFee = deliveryFee;
        o.tax = tax;
        o.finalPayableAmount = finalPayableAmount;
        o.stockRestored = stockRestored;
        o.items = new ArrayList<>(items);
        o.statusHistory = new ArrayList<>(statusHistory);
        o.ensureStateInitialized();
        return o;
    }

    /** No-arg constructor. */
    protected E204866DeliveryOrder() {
    }

    E204866DeliveryOrder(String orderId, String invoiceNumber, E204866Customer customer,
                         List<OrderItem> items, String deliveryAddress,
                         String orderDate, String deliveryDate, String deliveryTimeSlot,
                         OrderStatus initialStatus, E204866Product.Category pricingCategory,
                         E204866Invoice.BillComponent bill) {
        this.orderId = orderId;
        this.invoiceNumber = invoiceNumber;
        this.customerId = customer.getCustomerId();
        this.customerName = customer.getFullName();
        this.customerNic = customer.getNic();
        this.customerContact = customer.getContactNumber();
        this.customerEmail = customer.getEmail();
        this.items = new ArrayList<>(items);
        this.deliveryAddress = deliveryAddress;
        this.orderDate = orderDate;
        this.deliveryDate = deliveryDate;
        this.deliveryTimeSlot = deliveryTimeSlot;
        this.status = initialStatus;
        this.state = OrderState.fromStatus(initialStatus);
        this.pricingCategory = pricingCategory;


        this.productTotal = bill.getProductTotal();
        this.discount = bill.getDiscount();
        this.deliveryFee = bill.getDeliveryFee();
        this.tax = bill.getTax();
        this.finalPayableAmount = bill.getAmount();


        this.stockRestored = false;
        this.statusHistory.add(new StatusHistoryEntry(
                initialStatus.getDisplayName(),
                "Order placed for delivery on " + deliveryDate + " (" + deliveryTimeSlot + ")."));
    }

    /** Ensures transient state and observer list are initialized after loading from file. */
    public void ensureStateInitialized() {
        if (this.state == null) {
            this.state = OrderState.fromStatus(this.status);
        }
        if (this.observers == null) {
            this.observers = new ArrayList<>();
        }
        if (this.statusHistory == null) {
            this.statusHistory = new ArrayList<>();
        }
        if (this.items == null) {
            this.items = new ArrayList<>();
        }
    }

    public void addObserver(OrderObserver observer) {
        ensureStateInitialized();
        if (observer != null && !observers.contains(observer)) {
            observers.add(observer);
        }
    }

    public void removeObserver(OrderObserver observer) {
        ensureStateInitialized();
        observers.remove(observer);
    }

    public void notifyObservers(String eventMessage) {
        ensureStateInitialized();
        for (OrderObserver observer : new ArrayList<>(observers)) {
            observer.onOrderStatusChanged(this, eventMessage);
        }
    }

    // --- State Pattern Delegations ---

    public void dispatchForDelivery() {
        ensureStateInitialized();
        state.dispatchForDelivery(this);
    }

    public void markDelivered() {
        ensureStateInitialized();
        state.markDelivered(this);
    }

    public void cancel() {
        ensureStateInitialized();
        state.cancel(this);
    }

    public boolean canCancel() {
        ensureStateInitialized();
        return state.canCancel();
    }

    void applyStateTransition(OrderState newState, String message) {
        this.state = newState;
        this.status = newState.getStatus();
        this.statusHistory.add(new StatusHistoryEntry(this.status.getDisplayName(), message));
        notifyObservers(message);
    }

    // --- Stock Restoration Guard ---

    public boolean isStockRestored() {
        return stockRestored;
    }

    public void markStockRestored() {
        this.stockRestored = true;
    }

    // --- Getters ---

    public String getOrderId() {
        return orderId;
    }

    public String getInvoiceNumber() {
        return invoiceNumber;
    }

    public String getCustomerId() {
        return customerId;
    }

    public String getCustomerName() {
        return customerName;
    }

    public String getCustomerNic() {
        return customerNic;
    }

    public String getCustomerContact() {
        return customerContact;
    }

    public String getCustomerEmail() {
        return customerEmail;
    }

    public List<OrderItem> getItems() {
        return Collections.unmodifiableList(items);
    }

    public String getDeliveryAddress() {
        return deliveryAddress;
    }

    public String getOrderDate() {
        return orderDate;
    }

    public String getDeliveryDate() {
        return deliveryDate;
    }

    public String getDeliveryTimeSlot() {
        return deliveryTimeSlot;
    }

    public OrderStatus getStatus() {
        return status;
    }

    public List<StatusHistoryEntry> getStatusHistory() {
        ensureStateInitialized();
        return Collections.unmodifiableList(statusHistory);
    }

    public E204866Product.Category getPricingCategory() {
        return pricingCategory;
    }

    public BigDecimal getProductTotal() {
        return productTotal;
    }

    public BigDecimal getDiscount() {
        return discount;
    }

    public BigDecimal getDeliveryFee() {
        return deliveryFee;
    }

    public BigDecimal getTax() {
        return tax;
    }

    public BigDecimal getFinalPayableAmount() {
        return finalPayableAmount;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof E204866DeliveryOrder)) return false;
        E204866DeliveryOrder that = (E204866DeliveryOrder) o;
        return Objects.equals(orderId, that.orderId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(orderId);
    }

    // ==================== STATE PATTERN: ORDER LIFECYCLE ====================

    /**
     * State Pattern: Encapsulates order lifecycle states and enforces valid transitions.
     * Valid transitions:
     *   Placed -> Out for Delivery
     *   Placed -> Cancelled
     *   Out for Delivery -> Delivered
     */

    
    public interface OrderState {
        OrderStatus getStatus();
        void dispatchForDelivery(E204866DeliveryOrder order);
        void markDelivered(E204866DeliveryOrder order);
        void cancel(E204866DeliveryOrder order);
        boolean canCancel();

        static OrderState fromStatus(OrderStatus status) {
            if (status == null) {
                return new PlacedState();
            }
            switch (status) {
                case PLACED:
                    return new PlacedState();
                case OUT_FOR_DELIVERY:
                    return new OutForDeliveryState();
                case DELIVERED:
                    return new DeliveredState();
                case CANCELLED:
                    return new CancelledState();
                default:
                    throw new IllegalArgumentException("Unknown order status: " + status);
            }
        }
    }

    /** Initial state when an order is created. Can transition to Out for Delivery or Cancelled. */
    public static class PlacedState implements OrderState {
        @Override public OrderStatus getStatus() { return OrderStatus.PLACED; }

        @Override
        public void dispatchForDelivery(E204866DeliveryOrder order) {
            order.applyStateTransition(new OutForDeliveryState(),
                    "Order " + order.getOrderId() + " is now Out for Delivery.");
        }

        @Override
        public void markDelivered(E204866DeliveryOrder order) {
            throw new IllegalStateException(
                    "Invalid transition: Order must be Out for Delivery before it can be marked Delivered.");
        }

        @Override
        public void cancel(E204866DeliveryOrder order) {
            order.applyStateTransition(new CancelledState(),
                    "Order " + order.getOrderId() + " has been Cancelled.");
        }

        @Override public boolean canCancel() { return true; }
    }

    /** Order is currently with the delivery rider. Can only transition to Delivered. */
    public static class OutForDeliveryState implements OrderState {
        @Override public OrderStatus getStatus() { return OrderStatus.OUT_FOR_DELIVERY; }

        @Override
        public void dispatchForDelivery(E204866DeliveryOrder order) {
            throw new IllegalStateException("Order is already Out for Delivery.");
        }

        @Override


        public void markDelivered(E204866DeliveryOrder order) {
            order.applyStateTransition(new DeliveredState(),
                    "Order " + order.getOrderId() + " has been Delivered.");
        }

        @Override
        public void cancel(E204866DeliveryOrder order) {
            throw new IllegalStateException(
                    "Cancellation denied: Order cannot be cancelled once it is Out for Delivery.");
        }

        @Override public boolean canCancel() { return false; }
    }

    /** Terminal state: order has been delivered to the customer. */
    public static class DeliveredState implements OrderState {
        @Override public OrderStatus getStatus() { return OrderStatus.DELIVERED; }

        @Override
        public void dispatchForDelivery(E204866DeliveryOrder order) {
            throw new IllegalStateException("Invalid transition: Order has already been Delivered.");
        }

        @Override
        public void markDelivered(E204866DeliveryOrder order) {
            throw new IllegalStateException("Order is already Delivered.");
        }

        @Override
        public void cancel(E204866DeliveryOrder order) {
            throw new IllegalStateException("Cancellation denied: Delivered orders cannot be cancelled.");
        }

        @Override public boolean canCancel() { return false; }
    }

    /** Terminal state: order was cancelled before dispatch. */
    public static class CancelledState implements OrderState {
        @Override public OrderStatus getStatus() { return OrderStatus.CANCELLED; }

        @Override
        public void dispatchForDelivery(E204866DeliveryOrder order) {
            throw new IllegalStateException("Invalid transition: Cancelled orders cannot be dispatched.");
        }

        @Override
        public void markDelivered(E204866DeliveryOrder order) {
            throw new IllegalStateException("Invalid transition: Cancelled orders cannot be delivered.");
        }

        @Override
        public void cancel(E204866DeliveryOrder order) {
            throw new IllegalStateException("Order is already Cancelled.");
        }

        @Override public boolean canCancel() { return false; }
    }
}
