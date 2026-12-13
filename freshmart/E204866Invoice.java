package freshmart;

import java.io.BufferedWriter;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

/**
 * Generates formatted CLI invoices and order detail views from saved E204866DeliveryOrder data.
 * Uses the saved order's exact pricing breakdown so the invoice always matches checkout.
 */
public class E204866Invoice {

    /**
     * Decorator Pattern: Component interface for modular bill calculation.
     */
    public interface BillComponent {
        BigDecimal getAmount();
        BigDecimal getProductTotal();
        BigDecimal getDiscount();
        BigDecimal getDeliveryFee();
        BigDecimal getTax();
        String getBreakdown();
    }

    private final E204866DeliveryOrder order;

    public E204866Invoice(E204866DeliveryOrder order) {
        this.order = Objects.requireNonNull(order, "Order cannot be null.");
    }

    public E204866DeliveryOrder getOrder() {
        return order;
    }

    public String getInvoiceNumber() {
        return order.getInvoiceNumber();
    }

    public String toPlainText() {
        StringBuilder sb = new StringBuilder();
        sb.append("====================================================================\n");
        sb.append("                         FRESHMART GROCERY                          \n");
        sb.append("                   Freshness Delivered To Your Door                 \n");
        sb.append("====================================================================\n");
        sb.append(String.format("Invoice Number : %s%n", order.getInvoiceNumber()));
        sb.append(String.format("Order ID       : %s%n", order.getOrderId()));
        sb.append(String.format("Invoice Date   : %s%n", order.getOrderDate()));
        sb.append(String.format("Order Status   : %s%n", order.getStatus().getDisplayName()));
        sb.append("--------------------------------------------------------------------\n");
        sb.append("CUSTOMER & DELIVERY DETAILS\n");
        sb.append(String.format("Customer Name  : %s%n", order.getCustomerName()));
        sb.append(String.format("NIC            : %s%n", order.getCustomerNic()));
        sb.append(String.format("Contact Number : %s%n", order.getCustomerContact()));
        sb.append(String.format("Email          : %s%n", order.getCustomerEmail()));
        sb.append(String.format("Address        : %s%n", order.getDeliveryAddress()));
        sb.append(String.format("Delivery Date  : %s%n", order.getDeliveryDate()));
        sb.append(String.format("Time Slot      : %s%n", order.getDeliveryTimeSlot()));
        sb.append("--------------------------------------------------------------------\n");
        sb.append(String.format("%-8s %-22s %-14s %10s %5s %12s%n",
                "ID", "Product", "Category", "Unit(LKR)", "Qty", "Total(LKR)"));
        sb.append("--------------------------------------------------------------------\n");
        for (E204866DeliveryOrder.OrderItem item : order.getItems()) {
            String name = item.getProductName();
            if (name.length() > 21) name = name.substring(0, 18) + "...";
            String cat = item.getCategory().getDisplayName();
            if (cat.length() > 13) cat = cat.substring(0, 10) + "...";
            sb.append(String.format("%-8s %-22s %-14s %10s %5d %12s%n",
                    item.getProductId(),
                    name,
                    cat,
                    formatAmount(item.getUnitPrice()),
                    item.getQuantity(),
                    formatAmount(item.getLineTotal())));
        }
        sb.append("--------------------------------------------------------------------\n");
        sb.append(String.format("Pricing Tier   : %s%n",
                order.getPricingCategory() != null ? order.getPricingCategory().getDisplayName() : "Standard"));        
        sb.append(String.format("Product Total  : LKR %12s%n", formatAmount(order.getProductTotal())));
        sb.append(String.format("Discount       : -LKR %11s%n", formatAmount(order.getDiscount())));
        sb.append(String.format("Delivery Fee   : LKR %12s%n", formatAmount(order.getDeliveryFee())));
        sb.append(String.format("Tax            : LKR %12s%n", formatAmount(order.getTax())));
        sb.append("====================================================================\n");
        sb.append(String.format("FINAL PAYABLE  : LKR %12s%n", formatAmount(order.getFinalPayableAmount())));
        sb.append("====================================================================\n");
        sb.append("Thank you for shopping with FreshMart!\n");
        return sb.toString();
    }

    public void printToConsole() {
        System.out.println();
        System.out.println(toPlainText());
    }

    public void exportToFile(String filePath) throws IOException {
        try (BufferedWriter writer = new BufferedWriter(
                new OutputStreamWriter(new FileOutputStream(filePath, false), StandardCharsets.UTF_8))) {
            writer.write(toPlainText());
        }
    }

    public static void printOrderDetails(E204866DeliveryOrder order) {
        E204866Invoice invoice = new E204866Invoice(order);
        invoice.printToConsole();
        System.out.println("ORDER STATUS HISTORY:");
        for (E204866DeliveryOrder.StatusHistoryEntry entry : order.getStatusHistory()) {
            System.out.printf("  [%s] %s - %s%n",
                    entry.getTimestamp(), entry.getStatus(), entry.getNote());
        }
        System.out.println("--------------------------------------------------------------------");
    }

    private static String formatAmount(BigDecimal value) {
        return value == null ? "0.00" : String.format("%,.2f", value);
    }
}
