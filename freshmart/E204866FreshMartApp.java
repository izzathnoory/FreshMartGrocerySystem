package freshmart;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Scanner;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Complete CLI entry point for the FreshMart Grocery Delivery System.
 * Houses the plain-text (.txt) persistence store, application service layer,
 * and interactive command-line portals for Administrator and Customer workflows.
 */
public class E204866FreshMartApp {

    private final FreshMartService service;
    private final Scanner scanner;

    public E204866FreshMartApp() {
        this(new FreshMartService(), new Scanner(System.in));
    }

    public E204866FreshMartApp(FreshMartService service, Scanner scanner) {
        this.service = service;
        this.scanner = scanner;
    }

    public static void main(String[] args) {
        new E204866FreshMartApp().start();
    }

    public void start() {
        while (true) {
            printBanner("FRESHMART GROCERY DELIVERY SYSTEM (LKR)");
            System.out.println("1. Admin Portal    (Manage products, inventory, customers & orders)");
            System.out.println("2. Customer Portal (Browse groceries, cart, checkout & track orders)");
            System.out.println("0. Exit");
            String choice = prompt("Select an option: ");
            if (choice == null || "0".equals(choice)) {
                System.out.println("\nThank you for using FreshMart. Goodbye!");
                return;
            }
            switch (choice) {
                case "1":
                    handleAdminAuth();
                    break;
                case "2":
                    handleCustomerAccess();
                    break;
                default:
                    printError("Invalid choice. Please enter 1, 2, or 0.");
            }
        }
    }

    // ==================== ADMIN AUTH & PORTAL ====================

    private void handleAdminAuth() {
        if (!service.hasAdminAccount()) {
            printBanner("FIRST-RUN ADMINISTRATOR INITIALIZATION");
            System.out.println("No administrator account exists yet. Create one now (stored securely hashed).");
            String username = prompt("Admin Username (min 3 chars, or 0 to cancel): ");
            if (username == null || "0".equals(username)) return;
            String password = prompt("Password (min 6 chars, letters & numbers): ");
            String confirm = prompt("Confirm Password: ");
            if (password == null || !password.equals(confirm)) {
                printError("Passwords do not match.");
                return;
            }
            try {
                service.createInitialAdmin(username, password);
                service.loginAdmin(username, password);
                printSuccess("Administrator account initialized securely.");
                runAdminPortal();
            } catch (Exception ex) {
                printError(ex.getMessage());
            }
            return;
        }

        printBanner("ADMINISTRATOR LOGIN");
        String username = prompt("Admin Username (or 0 to go back): ");
        if (username == null || "0".equals(username)) return;
        String password = prompt("Password: ");
        if (username.isEmpty() || password == null || password.isEmpty()) {
            printError("Admin username and password are required.");
            return;
        }
        if (service.loginAdmin(username, password)) {
            printSuccess("Welcome, " + service.getCurrentAdminUsername() + "!");
            runAdminPortal();
        } else {
            printError("Invalid administrator credentials.");
        }
    }

    private void runAdminPortal() {
        while (true) {
            printBanner("ADMIN PORTAL  |  Signed in: " + service.getCurrentAdminUsername());
            System.out.println("1. Admin Dashboard");
            System.out.println("2. Product Management");
            System.out.println("3. Inventory Management");
            System.out.println("4. Customer Management");
            System.out.println("5. Order Management");
            System.out.println("0. Logout");
            String choice = prompt("Select an option: ");
            if (choice == null || "0".equals(choice)) {
                service.logout();
                printSuccess("Logged out from Admin Portal.");
                return;
            }
            switch (choice) {
                case "1": showAdminDashboard(); break;
                case "2": runProductManagementMenu(); break;
                case "3": runInventoryManagementMenu(); break;
                case "4": runCustomerManagementMenu(); break;
                case "5": runAdminOrderManagementMenu(); break;
                default: printError("Invalid option.");
            }
        }
    }

    private void showAdminDashboard() {
        printBanner("ADMINISTRATOR DASHBOARD");
        System.out.printf("Total Products        : %-6d | Total Customers     : %d%n",
                service.getAllProducts().size(), service.getAllCustomers().size());
        System.out.printf("Total Orders          : %-6d | Pending (Placed)    : %d%n",
                service.getAllOrders().size(), service.countOrdersByStatus(E204866DeliveryOrder.OrderStatus.PLACED));
        System.out.printf("Out for Delivery      : %-6d | Delivered Orders    : %d%n",
                service.countOrdersByStatus(E204866DeliveryOrder.OrderStatus.OUT_FOR_DELIVERY),
                service.countOrdersByStatus(E204866DeliveryOrder.OrderStatus.DELIVERED));
        System.out.printf("Low Stock Products    : %-6d | Out of Stock        : %d%n",
                service.countProductsByStockStatus(E204866Product.StockStatus.LOW_STOCK),
                service.countProductsByStockStatus(E204866Product.StockStatus.OUT_OF_STOCK));

        System.out.println("\n--- Product Category Summary ---");
        for (E204866Product.Category cat : E204866Product.Category.values()) {
            E204866Product.PricingStrategy s = E204866Product.PricingStrategy.forCategory(cat);
            System.out.printf("  %-22s | Products: %-3d | Delivery: %s | Min Order: %s%n",
                    cat.getDisplayName(), service.countProductsByCategory(cat),
                    formatLkr(s.getDeliveryFee()), formatLkr(s.getMinimumOrderValue()));
        }

        System.out.println("\n--- Low & Out of Stock Alerts ---");
        boolean anyAlert = false;
        for (E204866Product p : service.getAllProducts()) {
            if (p.getStockStatus() != E204866Product.StockStatus.IN_STOCK) {
                System.out.printf("  [%-12s] %-8s %-26s Qty: %d%n",
                        p.getStockStatus().getDisplayName(), p.getProductId(), p.getName(), p.getStockQuantity());
                anyAlert = true;
            }
        }
        if (!anyAlert) System.out.println("  All products are sufficiently stocked.");

        System.out.println("\n--- Recent Orders ---");
        List<E204866DeliveryOrder> orders = service.getAllOrders();
        if (orders.isEmpty()) {
            System.out.println("  No orders placed yet.");
        } else {
            for (int i = 0; i < Math.min(5, orders.size()); i++) {
                E204866DeliveryOrder o = orders.get(i);
                System.out.printf("  %-18s | %-18s | %s | %s | %s%n",
                        o.getOrderId(), o.getCustomerName(), o.getDeliveryDate(),
                        formatLkr(o.getFinalPayableAmount()), o.getStatus().getDisplayName());
            }
        }
        pause();
    }

    private void runProductManagementMenu() {
        while (true) {
            printBanner("PRODUCT MANAGEMENT");
            System.out.println("1. View All Products");
            System.out.println("2. Search / Filter Products");
            System.out.println("3. Add Product");
            System.out.println("4. Update Product");
            System.out.println("5. Update Stock Quantity");
            System.out.println("6. Remove Product");
            System.out.println("0. Back");
            String choice = prompt("Select an option: ");
            if (choice == null || "0".equals(choice)) return;
            switch (choice) {
                case "1":
                    printProductTable(service.getAllProducts());
                    pause();
                    break;
                case "2":
                    String q = prompt("Search query (Name or ID, leave blank to filter by category): ");
                    E204866Product.Category catFilter = (q == null || q.trim().isEmpty())
                            ? promptOptionalCategory()
                            : null;
                    printProductTable(service.searchProducts(q, catFilter));
                    pause();
                    break;
                case "3":
                    try {
                        String id;
                        while (true) {
                            id = prompt("Product ID (unique, e.g., VEG001, or 0 to cancel): ");
                            if (id == null || "0".equals(id)) {
                                id = null;
                                break;
                            }
                            if (id.trim().isEmpty()) {
                                printError("Product ID is required.");
                                continue;
                            }
                            if (service.findProductById(id) != null) {
                                printError("Product ID '" + id.trim().toUpperCase()
                                        + "' already exists. Please enter a new Product ID.");
                                continue;
                            }
                            break;
                        }
                        if (id == null) break;
                        String name = prompt("Product Name: ");
                        E204866Product.Category cat = promptRequiredCategory();
                        if (cat == null) break;
                        BigDecimal price = promptBigDecimal("Unit Price (LKR): ");
                        int qty = promptInt("Stock Quantity: ");
                        E204866Product added = service.addProduct(id, name, cat, price, qty);
                        printSuccess("Added product: " + added);
                    } catch (Exception ex) {
                        printError(ex.getMessage());
                    }
                    break;
                case "4":
                    try {
                        printProductTable(service.getAllProducts());
                        String id = prompt("Enter Product ID to update: ");
                        E204866Product existing = service.findProductById(id);
                        if (existing == null) {
                            printError("Product not found: " + id);
                            break;
                        }
                        String name = prompt("New Name [" + existing.getName() + "]: ");
                        if (name == null || name.isEmpty()) name = existing.getName();
                        E204866Product.Category cat = promptRequiredCategory();
                        if (cat == null) break;
                        BigDecimal price = promptBigDecimal("New Unit Price (LKR): ");
                        int qty = promptInt("New Stock Quantity: ");
                        service.updateProduct(existing.getProductId(), name, cat, price, qty);
                        printSuccess("Updated product: " + existing);
                    } catch (Exception ex) {
                        printError(ex.getMessage());
                    }
                    break;
                case "5":
                    try {
                        printProductTable(service.getAllProducts());
                        String id = prompt("Enter Product ID: ");
                        int qty = promptInt("New Stock Quantity: ");
                        service.updateProductStock(id, qty);
                        printSuccess("Stock updated.");
                    } catch (Exception ex) {
                        printError(ex.getMessage());
                    }
                    break;
                case "6":
                    try {
                        printProductTable(service.getAllProducts());
                        String id = prompt("Enter Product ID to remove: ");
                        E204866Product p = service.findProductById(id);
                        if (p == null) {
                            printError("Product not found: " + id);
                            break;
                        }
                        if (confirm("Delete '" + p.getName() + "' (" + p.getProductId() + ")?")) {
                            service.removeProduct(p.getProductId());
                            printSuccess("Product removed.");
                        } else {
                            System.out.println("Deletion cancelled.");
                        }
                    } catch (Exception ex) {
                        printError(ex.getMessage());
                    }
                    break;
                default:
                    printError("Invalid option.");
            }
        }
    }

    private void runInventoryManagementMenu() {
        while (true) {
            printBanner("INVENTORY MANAGEMENT");
            System.out.printf("In Stock: %d  |  Low Stock (<= %d): %d  |  Out of Stock: %d%n%n",
                    service.countProductsByStockStatus(E204866Product.StockStatus.IN_STOCK),
                    E204866Product.LOW_STOCK_THRESHOLD,
                    service.countProductsByStockStatus(E204866Product.StockStatus.LOW_STOCK),
                    service.countProductsByStockStatus(E204866Product.StockStatus.OUT_OF_STOCK));
            System.out.println("1. View All Inventory");
            System.out.println("2. Filter In Stock");
            System.out.println("3. Filter Low Stock");
            System.out.println("4. Filter Out of Stock");
            System.out.println("5. Update Stock Quantity");
            System.out.println("0. Back");
            String choice = prompt("Select an option: ");
            if (choice == null || "0".equals(choice)) return;
            switch (choice) {
                case "1":
                    printProductTable(service.getAllProducts());
                    pause();
                    break;
                case "2":
                    printFilteredStock(E204866Product.StockStatus.IN_STOCK);
                    pause();
                    break;
                case "3":
                    printFilteredStock(E204866Product.StockStatus.LOW_STOCK);
                    pause();
                    break;
                case "4":
                    printFilteredStock(E204866Product.StockStatus.OUT_OF_STOCK);
                    pause();
                    break;
                case "5":
                    try {
                        String id = prompt("Enter Product ID: ");
                        int qty = promptInt("New Stock Quantity: ");
                        service.updateProductStock(id, qty);
                        printSuccess("Inventory updated.");
                    } catch (Exception ex) {
                        printError(ex.getMessage());
                    }
                    break;
                default:
                    printError("Invalid option.");
            }
        }
    }

    private void printFilteredStock(E204866Product.StockStatus status) {
        List<E204866Product> filtered = new ArrayList<>();
        for (E204866Product p : service.getAllProducts()) {
            if (p.getStockStatus() == status) filtered.add(p);
        }
        printProductTable(filtered);
    }

    private void runCustomerManagementMenu() {
        while (true) {
            printBanner("CUSTOMER MANAGEMENT");
            System.out.println("1. View All Customers");
            System.out.println("2. Search Customers (Name / NIC / Email)");
            System.out.println("3. View Customer Order History");
            System.out.println("0. Back");
            String choice = prompt("Select an option: ");
            if (choice == null || "0".equals(choice)) return;
            switch (choice) {
                case "1":
                    printCustomerTable(service.getAllCustomers());
                    pause();
                    break;
                case "2":
                    String q = prompt("Search query: ");
                    printCustomerTable(service.searchCustomers(q));
                    pause();
                    break;
                case "3":
                    printCustomerTable(service.getAllCustomers());
                    String cid = prompt("Enter Customer ID: ");
                    E204866Customer cust = service.findCustomerById(cid);
                    if (cust == null) {
                        printError("Customer not found.");
                    } else {
                        System.out.println("\nOrder History for " + cust.getFullName() + " (" + cust.getNic() + "):");
                        printOrderTable(service.getOrdersForCustomer(cust.getCustomerId()));
                    }
                    pause();
                    break;
                default:
                    printError("Invalid option.");
            }
        }
    }

    private void runAdminOrderManagementMenu() {
        while (true) {
            printBanner("ADMIN ORDER MANAGEMENT");
            System.out.println("1. View All Orders");
            System.out.println("2. Search / Filter Orders");
            System.out.println("3. View Order Details & Invoice");
            System.out.println("4. Mark Order Out for Delivery (State Pattern)");
            System.out.println("5. Mark Order Delivered (State Pattern)");
            System.out.println("6. Cancel Order (State Pattern + Stock Restore)");
            System.out.println("0. Back");
            String choice = prompt("Select an option: ");
            if (choice == null || "0".equals(choice)) return;
            switch (choice) {
                case "1":
                    printOrderTable(service.getAllOrders());
                    pause();
                    break;
                case "2":
                    String q = prompt("Search by Order ID or Customer (leave blank to filter by status): ");
                    E204866DeliveryOrder.OrderStatus st = (q == null || q.trim().isEmpty())
                            ? promptOptionalOrderStatus()
                            : null;
                    printOrderTable(service.searchOrders(q, st));
                    pause();
                    break;
                case "3":
                    E204866DeliveryOrder viewOrd = selectOrderFromList(service.getAllOrders());
                    if (viewOrd != null) {
                        E204866Invoice.printOrderDetails(viewOrd);
                        if (confirm("Export invoice to .txt file?")) {
                            String fileName = viewOrd.getInvoiceNumber() + ".txt";
                            try {
                                new E204866Invoice(viewOrd).exportToFile(fileName);
                                printSuccess("Invoice exported to " + fileName);
                            } catch (IOException ex) {
                                printError("Failed to export: " + ex.getMessage());
                            }
                        }
                        pause();
                    }
                    break;


                case "4":
                    E204866DeliveryOrder dispOrd = selectOrderFromList(service.getAllOrders());
                    if (dispOrd != null) {
                        try {
                            service.dispatchOrder(dispOrd);
                            printSuccess("Order " + dispOrd.getOrderId() + " is now Out for Delivery.");
                        } catch (Exception ex) {
                            printError(ex.getMessage());
                        }
                    }
                    pause();
                    break;

                case "5":
                    E204866DeliveryOrder delOrd = selectOrderFromList(service.getAllOrders());
                    if (delOrd != null) {
                        try {
                            service.deliverOrder(delOrd);
                            printSuccess("Order " + delOrd.getOrderId() + " marked as Delivered.");
                        } catch (Exception ex) {
                            printError(ex.getMessage());
                        }
                    }
                    pause();
                    break;

                case "6":
                    E204866DeliveryOrder canOrd = selectOrderFromList(service.getAllOrders());
                    if (canOrd != null) {
                        try {
                            service.cancelOrder(canOrd);
                            printSuccess("Order " + canOrd.getOrderId() + " cancelled and stock restored.");
                        } catch (Exception ex) {
                            printError(ex.getMessage());
                        }
                    }
                    pause();
                    break;



                default:
                    printError("Invalid option.");
            }
        }
    }

    // ==================== CUSTOMER ACCESS & PORTAL ====================

    private void handleCustomerAccess() {
        while (true) {
            printBanner("CUSTOMER PORTAL ACCESS");
            System.out.println("1. Customer Login");
            System.out.println("2. Customer Signup (Create Account)");
            System.out.println("3. Forgot Password");
            System.out.println("0. Back to Main Portal");
            String choice = prompt("Select an option: ");
            if (choice == null || "0".equals(choice)) return;
            switch (choice) {
                case "1":
                    String email = prompt("Email Address: ");
                    String pass = prompt("Password: ");
                    try {
                        service.loginCustomer(email, pass);
                        printSuccess("Login successful! Welcome, " + service.getCurrentCustomer().getFullName() + ".");
                        runCustomerPortal();
                        return;
                    } catch (Exception ex) {
                        printError(ex.getMessage());
                    }
                    break;
                case "2":
                    handleCustomerSignup();
                    break;
                case "3":
                    handleForgotPassword();
                    break;
                default:
                    printError("Invalid option.");
            }
        }
    }

    private void handleCustomerSignup() {
        printBanner("CUSTOMER SIGNUP");
        String nic = prompt("NIC (e.g., 991234567V or 199912345678): ");
        String name = prompt("Full Name: ");
        String phone = prompt("Contact Number (e.g., 0771234567): ");
        String addr = prompt("Delivery Address: ");
        String email = prompt("Email Address: ");
        String pass = prompt("Password (min 6 chars, letters & numbers): ");
        String conf = prompt("Confirm Password: ");
        try {
            E204866Customer c = service.registerCustomer(nic, name, phone, addr, email, pass, conf);
            printSuccess("Registration successful! Customer ID: " + c.getCustomerId() + ". You may now log in.");
        } catch (Exception ex) {
            printError(ex.getMessage());
        }
    }

    private void handleForgotPassword() {
        printBanner("RESET CUSTOMER PASSWORD");
        String email = prompt("Registered Email Address: ");
        String nic = prompt("Registered NIC: ");
        String newPass = prompt("New Password (min 6 chars, letters & numbers): ");
        String conf = prompt("Confirm New Password: ");
        try {
            service.resetCustomerPassword(email, nic, newPass, conf);
            printSuccess("Password reset successful. You may now log in.");
        } catch (Exception ex) {
            printError(ex.getMessage());
        }
    }

    private void runCustomerPortal() {
        while (true) {
            E204866Customer c = service.getCurrentCustomer();
            int cartUnits = service.getCartTotalUnits();
            int unread = service.getUnreadNotificationCount(c.getCustomerId());
            printBanner("FRESHMART STORE  |  Customer: " + c.getFullName());
            System.out.println("1. Customer Dashboard");
            System.out.println("2. Browse & Search Products");
            System.out.println("3. Shopping Cart (" + cartUnits + " items)");
            System.out.println("4. Checkout & Place Order");
            System.out.println("5. My Orders & Cancellation");
            System.out.println("6. My Profile");
            System.out.println("7. Notifications (" + unread + " unread)");
            System.out.println("0. Logout");
            String choice = prompt("Select an option: ");
            if (choice == null || "0".equals(choice)) {
                service.logout();
                printSuccess("Logged out.");
                return;
            }
            switch (choice) {
                case "1": showCustomerDashboard(); break;
                case "2": runBrowseProductsMenu(); break;
                case "3": runShoppingCartMenu(); break;
                case "4": runCheckoutFlow(); break;
                case "5": runCustomerOrdersMenu(); break;
                case "6": runCustomerProfileMenu(); break;
                case "7": showCustomerNotifications(); break;
                default: printError("Invalid option.");
            }
        }
    }

    private void showCustomerDashboard() {
        E204866Customer c = service.getCurrentCustomer();
        printBanner("CUSTOMER DASHBOARD - Welcome, " + c.getFullName());
        System.out.println("Categories: Vegetables | Fruits | Dairy | Household Essentials");
        E204866Invoice.BillComponent preview = service.previewCartBill();
        if (preview == null) {
            System.out.println("Shopping Cart: Empty");
        } else {
            System.out.printf("Shopping Cart: %d item(s) | Product Total: %s | Est. Payable: %s%n",
                    service.getCartTotalUnits(),
                    formatLkr(preview.getProductTotal()),
                    formatLkr(preview.getAmount()));
        }
        System.out.println("My Total Orders: " + service.getOrdersForCustomer(c.getCustomerId()).size());
        System.out.println("Unread Notifications: " + service.getUnreadNotificationCount(c.getCustomerId()));
        System.out.println("\n--- Featured Available Products ---");
        List<E204866Product> featured = new ArrayList<>();
        for (E204866Product p : service.getAllProducts()) {
            if (p.isAvailableForPurchase() && featured.size() < 6) featured.add(p);
        }
        printProductTable(featured);
        pause();
    }

    private void runBrowseProductsMenu() {
        while (true) {
            printBanner("BROWSE & SEARCH PRODUCTS");
            System.out.println("1. View All Products");
            System.out.println("2. Filter by Category");
            System.out.println("3. Search by Name or Product ID");
            System.out.println("4. Add Product to Cart");
            System.out.println("0. Back");
            String choice = prompt("Select an option: ");
            if (choice == null || "0".equals(choice)) return;
            switch (choice) {
                case "1":
                    printProductTable(service.getAllProducts());
                    pause();
                    break;
                case "2":
                    E204866Product.Category cat = promptOptionalCategory();
                    printProductTable(service.searchProducts("", cat));
                    pause();
                    break;
                case "3":
                    String q = prompt("Enter Product Name or ID: ");
                    printProductTable(service.searchProducts(q, null));
                    pause();
                    break;
                case "4":
                    printProductTable(service.getAllProducts());
                    try {
                        String id = prompt("Enter Product ID to add: ");
                        int qty = promptInt("Quantity: ");
                        service.addToCart(id, qty);
                        printSuccess("Added to shopping cart.");
                    } catch (Exception ex) {
                        printError(ex.getMessage());
                    }
                    break;
                default:
                    printError("Invalid option.");
            }
        }
    }

    private void runShoppingCartMenu() {
        while (true) {
            printBanner("SHOPPING CART");
            printCartDetails();
            System.out.println("\n1. Update Item Quantity");
            System.out.println("2. Remove Item");
            System.out.println("3. Clear Cart");
            System.out.println("4. Proceed to Checkout");
            System.out.println("0. Back");
            String choice = prompt("Select an option: ");
            if (choice == null || "0".equals(choice)) return;
            switch (choice) {
                case "1":
                    try {
                        String id = prompt("Product ID: ");
                        int qty = promptInt("New Quantity (0 to remove): ");
                        service.updateCartQuantity(id, qty);
                        printSuccess("Cart updated.");
                    } catch (Exception ex) {
                        printError(ex.getMessage());
                    }
                    break;
                case "2":
                    String id = prompt("Product ID to remove: ");
                    service.removeFromCart(id);
                    printSuccess("Item removed.");
                    break;
                case "3":
                    service.clearCart();
                    printSuccess("Cart cleared.");
                    break;
                case "4":
                    runCheckoutFlow();
                    return;
                default:
                    printError("Invalid option.");
            }
        }
    }

    private void printCartDetails() {
        Map<E204866Product, Integer> items = service.getCartItems();
        if (items.isEmpty()) {
            System.out.println("Your shopping cart is empty.");
            return;
        }
        System.out.printf("%-8s %-26s %-20s %12s %5s %14s%n",
                "ID", "Product", "Category", "Unit(LKR)", "Qty", "Line Total");
        System.out.println("---------------------------------------------------------------------------------------");
        BigDecimal subtotal = BigDecimal.ZERO;
        for (Map.Entry<E204866Product, Integer> e : items.entrySet()) {
            E204866Product p = e.getKey();
            int qty = e.getValue();
            BigDecimal line = p.getUnitPrice().multiply(BigDecimal.valueOf(qty));
            subtotal = subtotal.add(line);
            System.out.printf("%-8s %-26s %-20s %12s %5d %14s%n",
                    p.getProductId(), truncate(p.getName(), 25), p.getCategory().getDisplayName(),
                    formatLkr(p.getUnitPrice()), qty, formatLkr(line));
        }
        System.out.println("---------------------------------------------------------------------------------------");
        System.out.println("Cart Subtotal: " + formatLkr(subtotal));
        E204866Product.PricingStrategy s = service.getCartPricingStrategy();
        if (s != null) {
            System.out.printf("Pricing Tier: %s | Min Order: %s | Delivery Fee: %s%n",
                    s.getCategory().getDisplayName(),
                    formatLkr(s.getMinimumOrderValue()),
                    formatLkr(s.getDeliveryFee()));
        }
    }

    private void runCheckoutFlow() {
        if (service.getCartItems().isEmpty()) {
            printError("Your shopping cart is empty. Add products before checkout.");
            pause();
            return;
        }
        E204866Invoice.BillComponent bill = service.previewCartBill();
        E204866Product.PricingStrategy strategy = service.getCartPricingStrategy();
        if (bill != null && strategy != null
                && bill.getProductTotal().compareTo(strategy.getMinimumOrderValue()) < 0) {
            printError(String.format(
                    "Minimum order value for %s is %s. Your current cart subtotal is %s. Please add more items.",
                    strategy.getCategory().getDisplayName(),
                    formatLkr(strategy.getMinimumOrderValue()),
                    formatLkr(bill.getProductTotal())));
            pause();
            return;
        }

        printBanner("CHECKOUT & DELIVERY SCHEDULING");
        E204866Customer c = service.getCurrentCustomer();
        System.out.println("Default Delivery Address: " + c.getDeliveryAddress());
        String addr = prompt("Delivery Address (press Enter to use default): ");
        if (addr == null || addr.trim().isEmpty()) addr = c.getDeliveryAddress();

        String defaultDate = LocalDate.now().plusDays(1).toString();
        String dateInput = prompt("Delivery Date (YYYY-MM-DD, must be after today) [" + defaultDate + "]: ");
        if (dateInput == null || dateInput.trim().isEmpty()) dateInput = defaultDate;
        LocalDate deliveryDate;
        try {
            deliveryDate = LocalDate.parse(dateInput.trim());
        } catch (DateTimeParseException ex) {
            printError("Invalid date format. Use YYYY-MM-DD.");
            pause();
            return;
        }
        if (!deliveryDate.isAfter(LocalDate.now())) {
            printError("Same-day or past delivery is not allowed. Please select a date after " + LocalDate.now() + ".");
            pause();
            return;
        }

        System.out.println("\nAvailable Delivery Time Slots:");
        for (int i = 0; i < E204866DeliveryOrder.TIME_SLOTS.length; i++) {
            System.out.printf("  %d. %s%n", i + 1, E204866DeliveryOrder.TIME_SLOTS[i]);
        }
        int slotIdx;
        try {
            slotIdx = promptInt("Select Time Slot (1-" + E204866DeliveryOrder.TIME_SLOTS.length + "): ") - 1;
        } catch (IllegalArgumentException ex) {
            printError(ex.getMessage());
            pause();
            return;
        }
        if (slotIdx < 0 || slotIdx >= E204866DeliveryOrder.TIME_SLOTS.length) {
            printError("Invalid time slot selection.");
            pause();
            return;
        }
        String slot = E204866DeliveryOrder.TIME_SLOTS[slotIdx];

        System.out.println("\n--- Pricing Breakdown (Strategy + Decorator) ---");
        System.out.println(bill.getBreakdown());

        if (!confirm("\nConfirm and place this order?")) {
            System.out.println("Checkout cancelled.");
            pause();
            return;
        }
        try {
            E204866DeliveryOrder order = service.placeOrderFromCart(addr, deliveryDate, slot);
            printSuccess("Order " + order.getOrderId() + " placed successfully!");
            new E204866Invoice(order).printToConsole();
            pause();
        } catch (Exception ex) {
            printError(ex.getMessage());
            pause();
        }
    }

    private void runCustomerOrdersMenu() {
        while (true) {
            printBanner("MY ORDERS & ORDER HISTORY");
            List<E204866DeliveryOrder> myOrders = service.getOrdersForCustomer(service.getCurrentCustomer().getCustomerId());
            printOrderTable(myOrders);
            System.out.println("\n1. View Order Details & Status History");
            System.out.println("2. View / Export Invoice");
            System.out.println("3. Cancel Order");
            System.out.println("0. Back");
            String choice = prompt("Select an option: ");
            if (choice == null || "0".equals(choice)) return;
            switch (choice) {
                case "1":
                    E204866DeliveryOrder det = selectOrderFromList(myOrders);
                    if (det != null) {
                        E204866Invoice.printOrderDetails(det);
                        pause();
                    }
                    break;
                case "2":
                    E204866DeliveryOrder invOrd = selectOrderFromList(myOrders);
                    if (invOrd != null) {
                        E204866Invoice inv = new E204866Invoice(invOrd);
                        inv.printToConsole();
                        if (confirm("Export invoice to .txt file?")) {
                            String fileName = inv.getInvoiceNumber() + ".txt";
                            try {
                                inv.exportToFile(fileName);
                                printSuccess("Invoice exported to " + fileName);
                            } catch (IOException ex) {
                                printError("Failed to export: " + ex.getMessage());
                            }
                        }
                        pause();
                    }
                    break; 
                case "3":
                    E204866DeliveryOrder canOrd = selectOrderFromList(myOrders);
                    if (canOrd != null && confirm("Cancel order " + canOrd.getOrderId() + "?")) {
                        try {
                            service.cancelOrder(canOrd);
                            printSuccess("Order cancelled and product stock restored.");
                        } catch (Exception ex) {
                            printError(ex.getMessage());
                        }
                    }
                    break;
                default:
                    printError("Invalid option.");
            }
        }
    }

    private void runCustomerProfileMenu() {
        E204866Customer c = service.getCurrentCustomer();
        printBanner("MY PROFILE");
        System.out.println("Customer ID : " + c.getCustomerId());
        System.out.println("NIC         : " + c.getNic());
        System.out.println("Email       : " + c.getEmail());
        System.out.println("Full Name   : " + c.getFullName());
        System.out.println("Contact No  : " + c.getContactNumber());
        System.out.println("Address     : " + c.getDeliveryAddress());
        if (confirm("\nUpdate profile details?")) {
            String name = prompt("New Full Name [" + c.getFullName() + "]: ");
            if (name == null || name.trim().isEmpty()) name = c.getFullName();
            String phone = prompt("New Contact Number [" + c.getContactNumber() + "]: ");
            if (phone == null || phone.trim().isEmpty()) phone = c.getContactNumber();
            String addr = prompt("New Delivery Address [" + c.getDeliveryAddress() + "]: ");
            if (addr == null || addr.trim().isEmpty()) addr = c.getDeliveryAddress();
            try {
                service.updateCustomerProfile(c, name, phone, addr);
                printSuccess("Profile updated successfully.");
            } catch (Exception ex) {
                printError(ex.getMessage());
            }
        }
    }

    private void showCustomerNotifications() {
        E204866Customer c = service.getCurrentCustomer();
        printBanner("ORDER NOTIFICATIONS (Observer Pattern)");
        List<E204866Customer.NotificationRecord> list = service.getNotificationsForCustomer(c.getCustomerId());
        if (list.isEmpty()) {
            System.out.println("No notifications yet.");
        } else {
            for (E204866Customer.NotificationRecord n : list) {
                System.out.printf("[%s] (%s) %s - %s%n",
                        n.getTimestamp(), n.getStatus(), n.getOrderId(), n.getMessage());
            }
            service.markNotificationsRead(c.getCustomerId());
        }
        pause();
    }

    // ==================== CLI HELPERS ====================

    private void printProductTable(List<E204866Product> list) {
        if (list.isEmpty()) {
            System.out.println("No products found.");
            return;
        }
        System.out.printf("%-8s %-26s %-21s %13s %6s %-12s%n",
                "ID", "Product Name", "Category", "Price", "Stock", "Status");
        System.out.println("--------------------------------------------------------------------------------------------");
        for (E204866Product p : list) {
            System.out.printf("%-8s %-26s %-21s %13s %6d %-12s%n",
                    p.getProductId(), truncate(p.getName(), 25), p.getCategory().getDisplayName(),
                    formatLkr(p.getUnitPrice()), p.getStockQuantity(), p.getStockStatus().getDisplayName());
        }
    }

    private void printCustomerTable(List<E204866Customer> list) {
        if (list.isEmpty()) {
            System.out.println("No customers found.");
            return;
        }
        System.out.printf("%-10s %-20s %-14s %-13s %-24s%n",
                "ID", "Full Name", "NIC", "Contact", "Email");
        System.out.println("---------------------------------------------------------------------------------------");
        for (E204866Customer c : list) {
            System.out.printf("%-10s %-20s %-14s %-13s %-24s%n",
                    c.getCustomerId(), truncate(c.getFullName(), 19),
                    c.getNic(), c.getContactNumber(), truncate(c.getEmail(), 23));
        }
    }

    private void printOrderTable(List<E204866DeliveryOrder> list) {
        if (list.isEmpty()) {
            System.out.println("No orders found.");
            return;
        }
        System.out.printf("%-18s %-18s %-12s %-20s %14s %-16s%n",
                "Order ID", "Customer", "Del. Date", "Time Slot", "Total", "Status");
        System.out.println("--------------------------------------------------------------------------------------------------------");
        for (E204866DeliveryOrder o : list) {
            System.out.printf("%-18s %-18s %-12s %-20s %14s %-16s%n",
                    o.getOrderId(), truncate(o.getCustomerName(), 17),
                    o.getDeliveryDate(), o.getDeliveryTimeSlot(),
                    formatLkr(o.getFinalPayableAmount()), o.getStatus().getDisplayName());
        }
    }

    private E204866DeliveryOrder selectOrderFromList(List<E204866DeliveryOrder> list) {
        if (list.isEmpty()) {
            printError("No orders available.");
            return null;
        }
        String orderId = prompt("Enter Order ID: ");
        for (E204866DeliveryOrder o : list) {
            if (o.getOrderId().equalsIgnoreCase(orderId == null ? "" : orderId.trim())) {
                return o;
            }
        }
        printError("Order not found: " + orderId);
        return null;
    }

    private E204866Product.Category promptRequiredCategory() {
        E204866Product.Category[] cats = E204866Product.Category.values();
        System.out.println("Select Category:");
        for (int i = 0; i < cats.length; i++) {
            System.out.printf("  %d. %s%n", i + 1, cats[i].getDisplayName());
        }
        try {
            int idx = promptInt("Choice (1-" + cats.length + "): ") - 1;
            if (idx < 0 || idx >= cats.length) {
                printError("Invalid category choice.");
                return null;
            }
            return cats[idx];
        } catch (IllegalArgumentException ex) {
            printError(ex.getMessage());
            return null;
        }
    }

    private E204866Product.Category promptOptionalCategory() {
        E204866Product.Category[] cats = E204866Product.Category.values();
        System.out.println("Filter by Category (0 for All):");
        for (int i = 0; i < cats.length; i++) {
            System.out.printf("  %d. %s%n", i + 1, cats[i].getDisplayName());
        }
        try {
            int idx = promptInt("Choice (0-" + cats.length + "): ");
            if (idx == 0) return null;
            if (idx >= 1 && idx <= cats.length) return cats[idx - 1];
        } catch (IllegalArgumentException ignored) {
        }
        return null;
    }

    private E204866DeliveryOrder.OrderStatus promptOptionalOrderStatus() {
        E204866DeliveryOrder.OrderStatus[] statuses = E204866DeliveryOrder.OrderStatus.values();
        System.out.println("Filter by Status (0 for All):");
        for (int i = 0; i < statuses.length; i++) {
            System.out.printf("  %d. %s%n", i + 1, statuses[i].getDisplayName());
        }
        try {
            int idx = promptInt("Choice (0-" + statuses.length + "): ");
            if (idx == 0) return null;
            if (idx >= 1 && idx <= statuses.length) return statuses[idx - 1];
        } catch (IllegalArgumentException ignored) {
        }
        return null;
    }

    private String prompt(String label) {
        System.out.print(label);
        if (!scanner.hasNextLine()) return null;
        return scanner.nextLine().trim();
    }

    private int promptInt(String label) {
        String raw = prompt(label);
        try {
            return Integer.parseInt(raw == null ? "" : raw.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Please enter a valid whole number.");
        }
    }

    private BigDecimal promptBigDecimal(String label) {
        String raw = prompt(label);
        try {
            return new BigDecimal(raw == null ? "" : raw.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Please enter a valid decimal amount.");
        }
    }

    private boolean confirm(String message) {
        String ans = prompt(message + " (y/n): ");
        return ans != null && (ans.equalsIgnoreCase("y") || ans.equalsIgnoreCase("yes"));
    }

    private void pause() {
        System.out.print("\nPress Enter to continue...");
        if (scanner.hasNextLine()) scanner.nextLine();
    }

    private static void printBanner(String title) {
        System.out.println("\n====================================================================");
        System.out.println("  " + title);
        System.out.println("====================================================================");
    }

    private static void printError(String msg) {
        System.out.println("[ERROR] " + msg);
    }

    private static void printSuccess(String msg) {
        System.out.println(msg);
    }

    private static String formatLkr(BigDecimal amount) {
        return amount == null ? "LKR 0.00" : String.format("LKR %,.2f", amount);
    }

    private static String truncate(String s, int maxLen) {
        if (s == null) return "";
        return s.length() <= maxLen ? s : s.substring(0, maxLen - 3) + "...";
    }

    // =========================================================================
    // 1. PLAIN TEXT (.txt) DATA PERSISTENCE (File, BufferedReader, BufferedWriter)
    // =========================================================================
    public static class FreshMartDataStore {

        private static final Logger LOGGER = Logger.getLogger(FreshMartDataStore.class.getName());

        private final Path dataDir;
        private final File productsFile;
        private final File customersFile;
        private final File ordersFile;
        private final File invoicesFile;
        private final File notificationsFile;
        private final File adminFile;
        private final File cartsFile;

        public static class AdminAccount {
            private final String username;
            private final String passwordHash;
            private final String passwordSalt;
            private final String createdAt;

            public AdminAccount(String username, String passwordHash, String passwordSalt, String createdAt) {
                this.username = username;
                this.passwordHash = passwordHash;
                this.passwordSalt = passwordSalt;
                this.createdAt = createdAt;
            }

            public String getUsername() { return username; }
            public String getPasswordHash() { return passwordHash; }
            public String getPasswordSalt() { return passwordSalt; }
            public String getCreatedAt() { return createdAt; }
        }

        public FreshMartDataStore() {
            this("data");
        }

        public FreshMartDataStore(String dataDirectory) {
            this.dataDir = Paths.get(dataDirectory);
            this.productsFile = dataDir.resolve("products.txt").toFile();
            this.customersFile = dataDir.resolve("customers.txt").toFile();
            this.ordersFile = dataDir.resolve("orders.txt").toFile();
            this.invoicesFile = dataDir.resolve("invoices.txt").toFile();
            this.notificationsFile = dataDir.resolve("notifications.txt").toFile();
            this.adminFile = dataDir.resolve("admins.txt").toFile();
            this.cartsFile = dataDir.resolve("carts.txt").toFile();
            ensureDataDirectory();
        }

        public final void ensureDataDirectory() {
            try {
                if (!Files.exists(dataDir)) {
                    Files.createDirectories(dataDir);
                }
            } catch (IOException e) {
                LOGGER.log(Level.SEVERE, "Failed to create data directory: " + dataDir, e);
                throw new IllegalStateException("Unable to initialize data directory: " + e.getMessage(), e);
            }
        }

        public boolean productsFileExists() {
            return productsFile.exists();
        }

        public List<E204866Product> loadProducts() {
            List<E204866Product> list = new ArrayList<>();
            for (String line : readLines(productsFile)) {
                try {
                    String[] f = splitEscaped(line, '|');
                    if (f.length < 5) {
                        LOGGER.warning("Skipping malformed product line in " + productsFile.getName());
                        continue;
                    }
                    E204866Product p = new E204866Product(
                            unescape(f[0]),
                            unescape(f[1]),
                            E204866Product.Category.valueOf(unescape(f[2])),
                            new BigDecimal(unescape(f[3])),
                            Integer.parseInt(unescape(f[4]))
                    );
                    p.recalculateStockStatus();
                    list.add(p);
                } catch (Exception ex) {
                    LOGGER.log(Level.WARNING, "Failed to parse product line in " + productsFile.getName(), ex);
                }
            }
            return list;
        }

        public void saveProducts(List<E204866Product> products) {
            List<String> lines = new ArrayList<>();
            for (E204866Product p : products) {
                lines.add(String.join("|",
                        escape(p.getProductId()),
                        escape(p.getName()),
                        escape(p.getCategory().name()),
                        escape(p.getUnitPrice().toPlainString()),
                        String.valueOf(p.getStockQuantity()),
                        escape(p.getStockStatus().name())
                ));
            }
            writeLines(productsFile, lines);
        }

        public List<E204866Customer> loadCustomers() {
            List<E204866Customer> list = new ArrayList<>();
            for (String line : readLines(customersFile)) {
                try {
                    String[] f = splitEscaped(line, '|');
                    if (f.length < 9) {
                        LOGGER.warning("Skipping malformed customer line in " + customersFile.getName());
                        continue;
                    }
                    list.add(E204866Customer.fromPersistedFields(
                            unescape(f[0]), unescape(f[1]), unescape(f[2]),
                            unescape(f[3]), unescape(f[4]), unescape(f[5]),
                            unescape(f[6]), unescape(f[7]), unescape(f[8])
                    ));
                } catch (Exception ex) {
                    LOGGER.log(Level.WARNING, "Failed to parse customer line in " + customersFile.getName(), ex);
                }
            }
            return list;
        }

        public void saveCustomers(List<E204866Customer> customers) {
            List<String> lines = new ArrayList<>();
            for (E204866Customer c : customers) {
                lines.add(String.join("|",
                        escape(c.getCustomerId()),
                        escape(c.getNic()),
                        escape(c.getFullName()),
                        escape(c.getContactNumber()),
                        escape(c.getDeliveryAddress()),
                        escape(c.getEmail()),
                        escape(c.getPasswordHash()),
                        escape(c.getPasswordSalt()),
                        escape(c.getCreatedAt() != null ? c.getCreatedAt() : "")
                ));
            }
            writeLines(customersFile, lines);
        }

        public List<E204866DeliveryOrder> loadOrders() {
            List<E204866DeliveryOrder> list = new ArrayList<>();
            for (String line : readLines(ordersFile)) {
                try {
                    String[] f = splitEscaped(line, '|');
                    if (f.length < 21) {
                        LOGGER.warning("Skipping malformed order line in " + ordersFile.getName());
                        continue;
                    }
                    List<E204866DeliveryOrder.OrderItem> items = decodeItems(unescape(f[19]));
                    List<E204866DeliveryOrder.StatusHistoryEntry> history = decodeHistory(unescape(f[20]));
                    list.add(E204866DeliveryOrder.fromPersistedFields(
                            unescape(f[0]), unescape(f[1]), unescape(f[2]), unescape(f[3]),
                            unescape(f[4]), unescape(f[5]), unescape(f[6]), unescape(f[7]),
                            unescape(f[8]), unescape(f[9]), unescape(f[10]),
                            E204866DeliveryOrder.OrderStatus.valueOf(unescape(f[11])),
                            E204866Product.Category.valueOf(unescape(f[12])),
                            new BigDecimal(unescape(f[13])),
                            new BigDecimal(unescape(f[14])),
                            new BigDecimal(unescape(f[15])),
                            new BigDecimal(unescape(f[16])),
                            new BigDecimal(unescape(f[17])),
                            Boolean.parseBoolean(unescape(f[18])),
                            items, history
                    ));
                } catch (Exception ex) {
                    LOGGER.log(Level.WARNING, "Failed to parse order line in " + ordersFile.getName(), ex);
                }
            }
            return list;
        }

        public void saveOrders(List<E204866DeliveryOrder> orders) {
            List<String> lines = new ArrayList<>();
            for (E204866DeliveryOrder o : orders) {
                lines.add(String.join("|",
                        escape(o.getOrderId()),
                        escape(o.getInvoiceNumber()),
                        escape(o.getCustomerId()),
                        escape(o.getCustomerName()),
                        escape(o.getCustomerNic()),
                        escape(o.getCustomerContact()),
                        escape(o.getCustomerEmail()),
                        escape(o.getDeliveryAddress()),
                        escape(o.getOrderDate()),
                        escape(o.getDeliveryDate()),
                        escape(o.getDeliveryTimeSlot()),
                        escape(o.getStatus().name()),
                        escape(o.getPricingCategory().name()),
                        escape(o.getProductTotal().toPlainString()),
                        escape(o.getDiscount().toPlainString()),
                        escape(o.getDeliveryFee().toPlainString()),
                        escape(o.getTax().toPlainString()),
                        escape(o.getFinalPayableAmount().toPlainString()),
                        String.valueOf(o.isStockRestored()),
                        escape(encodeItems(o.getItems())),
                        escape(encodeHistory(o.getStatusHistory()))
                ));
            }
            writeLines(ordersFile, lines);
            saveInvoices(orders);
        }

        public void saveInvoices(List<E204866DeliveryOrder> orders) {
            List<String> lines = new ArrayList<>();
            for (E204866DeliveryOrder o : orders) {
                E204866Invoice invoice = new E204866Invoice(o);
                lines.add(invoice.toPlainText().trim());
                lines.add("---END_OF_INVOICE---");
            }
            writeLines(invoicesFile, lines);
        }

        public List<E204866Customer.NotificationRecord> loadNotifications() {
            List<E204866Customer.NotificationRecord> list = new ArrayList<>();
            for (String line : readLines(notificationsFile)) {
                try {
                    String[] f = splitEscaped(line, '|');
                    if (f.length < 7) {
                        LOGGER.warning("Skipping malformed notification line in " + notificationsFile.getName());
                        continue;
                    }
                    list.add(new E204866Customer.NotificationRecord(
                            unescape(f[0]), unescape(f[1]), unescape(f[2]),
                            unescape(f[3]), unescape(f[4]), unescape(f[5]),
                            Boolean.parseBoolean(unescape(f[6]))
                    ));
                } catch (Exception ex) {
                    LOGGER.log(Level.WARNING, "Failed to parse notification line in " + notificationsFile.getName(), ex);
                }
            }
            return list;
        }

        public void saveNotifications(List<E204866Customer.NotificationRecord> notifications) {
            List<String> lines = new ArrayList<>();
            for (E204866Customer.NotificationRecord n : notifications) {
                lines.add(String.join("|",
                        escape(n.getNotificationId()),
                        escape(n.getCustomerId()),
                        escape(n.getOrderId()),
                        escape(n.getStatus()),
                        escape(n.getMessage()),
                        escape(n.getTimestamp()),
                        String.valueOf(n.isRead())
                ));
            }
            writeLines(notificationsFile, lines);
        }

        public List<AdminAccount> loadAdmins() {
            List<AdminAccount> list = new ArrayList<>();
            for (String line : readLines(adminFile)) {
                try {
                    String[] f = splitEscaped(line, '|');
                    if (f.length < 4) {
                        LOGGER.warning("Skipping malformed admin line in " + adminFile.getName());
                        continue;
                    }
                    list.add(new AdminAccount(
                            unescape(f[0]), unescape(f[1]), unescape(f[2]), unescape(f[3])
                    ));
                } catch (Exception ex) {
                    LOGGER.log(Level.WARNING, "Failed to parse admin line in " + adminFile.getName(), ex);
                }
            }
            return list;
        }

        public void saveAdmins(List<AdminAccount> admins) {
            List<String> lines = new ArrayList<>();
            for (AdminAccount a : admins) {
                lines.add(String.join("|",
                        escape(a.getUsername()),
                        escape(a.getPasswordHash()),
                        escape(a.getPasswordSalt()),
                        escape(a.getCreatedAt() != null ? a.getCreatedAt() : "")
                ));
            }
            writeLines(adminFile, lines);
        }

        public Map<String, Integer> loadCartForCustomer(String customerId) {
            Map<String, Integer> customerCart = new LinkedHashMap<>();
            if (customerId == null) return customerCart;
            for (String line : readLines(cartsFile)) {
                try {
                    String[] f = splitEscaped(line, '|');
                    if (f.length < 3) continue;
                    String cid = unescape(f[0]);
                    if (customerId.equals(cid)) {
                        String pid = unescape(f[1]);
                        int qty = Integer.parseInt(unescape(f[2]));
                        if (qty > 0) customerCart.merge(pid, qty, Integer::sum);
                    }
                } catch (Exception ex) {
                    LOGGER.log(Level.WARNING, "Failed to parse cart line in " + cartsFile.getName(), ex);
                }
            }
            return customerCart;
        }

        public void saveCartForCustomer(String customerId, Map<String, Integer> customerCart) {
            if (customerId == null) return;
            List<String> lines = new ArrayList<>();
            for (String line : readLines(cartsFile)) {
                String[] f = splitEscaped(line, '|');
                if (f.length >= 3 && !customerId.equals(unescape(f[0]))) {
                    lines.add(line);
                }
            }
            if (customerCart != null) {
                for (Map.Entry<String, Integer> entry : customerCart.entrySet()) {
                    if (entry.getValue() != null && entry.getValue() > 0) {
                        lines.add(String.join("|",
                                escape(customerId),
                                escape(entry.getKey()),
                                String.valueOf(entry.getValue())));
                    }
                }
            }
            writeLines(cartsFile, lines);
        }

        private List<String> readLines(File file) {
            List<String> lines = new ArrayList<>();
            if (!file.exists()) return lines;
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (!line.trim().isEmpty()) lines.add(line);
                }
            } catch (IOException e) {
                LOGGER.log(Level.SEVERE, "Error reading text file: " + file.getPath(), e);
            }
            return lines;
        }

        private void writeLines(File file, List<String> lines) {
            ensureDataDirectory();
            try (BufferedWriter writer = new BufferedWriter(
                    new OutputStreamWriter(new FileOutputStream(file, false), StandardCharsets.UTF_8))) {
                for (String line : lines) {
                    writer.write(line);
                    writer.newLine();
                }
            } catch (IOException e) {
                LOGGER.log(Level.SEVERE, "Failed to write text file: " + file.getPath(), e);
                throw new IllegalStateException("Failed to persist data to " + file.getName(), e);
            }
        }

        private static String encodeItems(List<E204866DeliveryOrder.OrderItem> items) {
            List<String> encoded = new ArrayList<>();
            for (E204866DeliveryOrder.OrderItem item : items) {
                encoded.add(String.join(",",
                        escapeSub(item.getProductId()),
                        escapeSub(item.getProductName()),
                        escapeSub(item.getCategory().name()),
                        escapeSub(item.getUnitPrice().toPlainString()),
                        String.valueOf(item.getQuantity())
                ));
            }
            return String.join(";", encoded);
        }

        private static List<E204866DeliveryOrder.OrderItem> decodeItems(String raw) {
            List<E204866DeliveryOrder.OrderItem> items = new ArrayList<>();
            if (raw == null || raw.isEmpty()) return items;
            for (String entry : splitEscaped(raw, ';')) {
                if (entry.isEmpty()) continue;
                String[] f = splitEscaped(entry, ',');
                if (f.length >= 5) {
                    items.add(new E204866DeliveryOrder.OrderItem(
                            unescapeSub(f[0]),
                            unescapeSub(f[1]),
                            E204866Product.Category.valueOf(unescapeSub(f[2])),
                            new BigDecimal(unescapeSub(f[3])),
                            Integer.parseInt(unescapeSub(f[4]))
                    ));
                }
            }
            return items;
        }

        private static String encodeHistory(List<E204866DeliveryOrder.StatusHistoryEntry> history) {
            List<String> encoded = new ArrayList<>();
            for (E204866DeliveryOrder.StatusHistoryEntry h : history) {
                encoded.add(String.join(",",
                        escapeSub(h.getStatus()),
                        escapeSub(h.getTimestamp()),
                        escapeSub(h.getNote())
                ));
            }
            return String.join(";", encoded);
        }

        private static List<E204866DeliveryOrder.StatusHistoryEntry> decodeHistory(String raw) {
            List<E204866DeliveryOrder.StatusHistoryEntry> list = new ArrayList<>();
            if (raw == null || raw.isEmpty()) return list;
            for (String entry : splitEscaped(raw, ';')) {
                if (entry.isEmpty()) continue;
                String[] f = splitEscaped(entry, ',');
                if (f.length >= 3) {
                    list.add(new E204866DeliveryOrder.StatusHistoryEntry(
                            unescapeSub(f[0]), unescapeSub(f[1]), unescapeSub(f[2])
                    ));
                }
            }
            return list;
        }

        // Escape delimiters and newlines so pipe-delimited .txt records remain single-line and parseable
        private static String escape(String s) {
            if (s == null) return "";
            return s.replace("\\", "\\\\")
                    .replace("|", "\\|")
                    .replace("\r", "\\r")
                    .replace("\n", "\\n");
        }

        private static String unescape(String s) {
            if (s == null) return "";
            StringBuilder out = new StringBuilder();
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                if (c == '\\' && i + 1 < s.length()) {
                    char next = s.charAt(++i);
                    if (next == 'n') out.append('\n');
                    else if (next == 'r') out.append('\r');
                    else out.append(next);
                } else {
                    out.append(c);
                }
            }
            return out.toString();
        }

        private static String escapeSub(String s) {
            if (s == null) return "";
            return s.replace("\\", "\\\\")
                    .replace(",", "\\,")
                    .replace(";", "\\;");
        }

        private static String unescapeSub(String s) {
            if (s == null) return "";
            StringBuilder out = new StringBuilder();
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                if (c == '\\' && i + 1 < s.length()) {
                    out.append(s.charAt(++i));
                } else {
                    out.append(c);
                }
            }
            return out.toString();
        }

        private static String[] splitEscaped(String s, char delimiter) {
            List<String> parts = new ArrayList<>();
            StringBuilder current = new StringBuilder();
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                if (c == '\\' && i + 1 < s.length()) {
                    current.append(c).append(s.charAt(++i));
                } else if (c == delimiter) {
                    parts.add(current.toString());
                    current.setLength(0);
                } else {
                    current.append(c);
                }
            }
            parts.add(current.toString());
            return parts.toArray(new String[0]);
        }
    }

    // =========================================================================
    // 2. APPLICATION SERVICE LAYER
    // =========================================================================
    public static class FreshMartService {

        private static final Logger LOGGER = Logger.getLogger(FreshMartService.class.getName());

        private final FreshMartDataStore dataStore;
        private final List<E204866Product> products = new ArrayList<>();
        private final Map<String, E204866Product> productIndex = new HashMap<>();
        private final List<E204866Customer> customers = new ArrayList<>();
        private final List<E204866DeliveryOrder> orders = new ArrayList<>();
        private final List<E204866Customer.NotificationRecord> notifications = new ArrayList<>();
        private final List<FreshMartDataStore.AdminAccount> admins = new ArrayList<>();
        private final Map<String, Integer> cart = new LinkedHashMap<>();

        private E204866Customer currentCustomer;
        private String currentAdminUsername;

        public FreshMartService() {
            this(new FreshMartDataStore());
        }

        public FreshMartService(FreshMartDataStore dataStore) {
            this.dataStore = dataStore;
            loadAllData();
        }

        public final void loadAllData() {
            products.clear();
            productIndex.clear();
            customers.clear();
            orders.clear();
            notifications.clear();
            admins.clear();

            boolean hadProductsFile = dataStore.productsFileExists();
            List<E204866Product> loadedProducts = dataStore.loadProducts();
            for (E204866Product p : loadedProducts) {
                products.add(p);
                productIndex.put(p.getProductId(), p);
            }

            if (!hadProductsFile && products.isEmpty()) {
                seedSampleProducts();
                dataStore.saveProducts(products);
            }

            customers.addAll(dataStore.loadCustomers());
            for (E204866Customer c : customers) {
                attachNotificationListener(c);
            }

            orders.addAll(dataStore.loadOrders());
            for (E204866DeliveryOrder order : orders) {
                order.ensureStateInitialized();
                E204866Customer owner = findCustomerById(order.getCustomerId());
                if (owner != null) {
                    order.addObserver(owner);
                }
            }

            notifications.addAll(dataStore.loadNotifications());
            admins.addAll(dataStore.loadAdmins());
        }

        private void attachNotificationListener(E204866Customer customer) {
            customer.setNotificationListener(record -> {
                notifications.add(0, record);
                dataStore.saveNotifications(notifications);
            });
        }

        private void seedSampleProducts() {
            addSeedProduct("VEG001", "Organic Carrots (500g)", E204866Product.Category.VEGETABLES, "350.00", 45);
            addSeedProduct("VEG002", "Fresh Tomatoes (1kg)", E204866Product.Category.VEGETABLES, "480.00", 30);
            addSeedProduct("VEG003", "Red Onions (1kg)", E204866Product.Category.VEGETABLES, "520.00", 8);
            addSeedProduct("FRT001", "Cavendish Bananas (1kg)", E204866Product.Category.FRUITS, "420.00", 40);
            addSeedProduct("FRT002", "Red Apples (6 Pack)", E204866Product.Category.FRUITS, "1150.00", 25);
            addSeedProduct("FRT003", "Fresh Papaya (1kg)", E204866Product.Category.FRUITS, "380.00", 0);
            addSeedProduct("DRY001", "Fresh Full Cream Milk (1L)", E204866Product.Category.DAIRY, "550.00", 50);
            addSeedProduct("DRY002", "Cheddar Cheese Block (250g)", E204866Product.Category.DAIRY, "1450.00", 15);
            addSeedProduct("DRY003", "Greek Yogurt Cup (400g)", E204866Product.Category.DAIRY, "790.00", 6);
            addSeedProduct("HSE001", "Dishwashing Liquid (750ml)", E204866Product.Category.HOUSEHOLD_ESSENTIALS, "680.00", 35);
            addSeedProduct("HSE002", "Laundry Detergent (2kg)", E204866Product.Category.HOUSEHOLD_ESSENTIALS, "2200.00", 20);
            addSeedProduct("HSE003", "Paper Towels (4 Rolls)", E204866Product.Category.HOUSEHOLD_ESSENTIALS, "1250.00", 18);
        }

        private void addSeedProduct(String id, String name, E204866Product.Category cat, String price, int qty) {
            E204866Product p = new E204866Product(id, name, cat, new BigDecimal(price), qty);
            products.add(p);
            productIndex.put(p.getProductId(), p);
        }

        public boolean hasAdminAccount() { return !admins.isEmpty(); }

        public void createInitialAdmin(String username, String password) {
            if (!admins.isEmpty()) {
                throw new IllegalStateException("Administrator account has already been initialized.");
            }
            if (username == null || username.trim().length() < 3) {
                throw new IllegalArgumentException("Admin username must be at least 3 characters.");
            }
            if (!E204866Customer.isStrongPassword(password)) {
                throw new IllegalArgumentException(
                        "Admin password must be at least 6 characters and contain letters and numbers.");
            }
            String salt = E204866Customer.generateSalt();
            String hash = E204866Customer.hashPassword(password, salt);
            String createdAt = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
            admins.add(new FreshMartDataStore.AdminAccount(username.trim(), hash, salt, createdAt));
            dataStore.saveAdmins(admins);
        }

        public boolean loginAdmin(String username, String password) {
            if (username == null || password == null || username.trim().isEmpty() || password.isEmpty()) {
                return false;
            }
            for (FreshMartDataStore.AdminAccount admin : admins) {
                if (admin.getUsername().equalsIgnoreCase(username.trim())) {
                    String candidate = E204866Customer.hashPassword(password, admin.getPasswordSalt());
                    boolean match = MessageDigest.isEqual(
                            candidate.getBytes(StandardCharsets.UTF_8),
                            admin.getPasswordHash().getBytes(StandardCharsets.UTF_8)
                    );
                    if (match) {
                        this.currentAdminUsername = admin.getUsername();
                        this.currentCustomer = null;
                        return true;
                    }
                }
            }
            return false;
        }

        public String getCurrentAdminUsername() { return currentAdminUsername; }

        public E204866Customer registerCustomer(String nic, String fullName, String contactNumber,
                                                String deliveryAddress, String email,
                                                String password, String confirmPassword) {
            if (password == null || !password.equals(confirmPassword)) {
                throw new IllegalArgumentException("Password and Confirm Password do not match.");
            }
            if (!E204866Customer.isValidNic(nic)) {
                throw new IllegalArgumentException("Invalid NIC format. Use 9 digits + V/X or 12 digits.");
            }
            if (!E204866Customer.isValidEmail(email)) {
                throw new IllegalArgumentException("Invalid email address format.");
            }

            String normalizedNic = nic.trim().toUpperCase();
            String normalizedEmail = email.trim().toLowerCase();

            for (E204866Customer existing : customers) {
                if (existing.getNic().equalsIgnoreCase(normalizedNic)) {
                    throw new IllegalArgumentException("A customer with this NIC is already registered.");
                }
                if (existing.getEmail().equalsIgnoreCase(normalizedEmail)) {
                    throw new IllegalArgumentException("A customer with this email address is already registered.");
                }
            }

            String customerId = "CUS-" + String.format("%04d", customers.size() + 1);
            while (findCustomerById(customerId) != null) {
                customerId = "CUS-" + System.currentTimeMillis();
            }

            E204866Customer customer = new E204866Customer(
                    customerId, normalizedNic, fullName, contactNumber, deliveryAddress, normalizedEmail, password
            );
            attachNotificationListener(customer);
            customers.add(customer);
            dataStore.saveCustomers(customers);
            return customer;
        }

        public E204866Customer loginCustomer(String email, String password) {
            if (email == null || email.trim().isEmpty() || password == null || password.isEmpty()) {
                throw new IllegalArgumentException("Email address and password are required.");
            }
            if (!E204866Customer.isValidEmail(email)) {
                throw new IllegalArgumentException("Please enter a valid email address.");
            }
            String normalizedEmail = email.trim().toLowerCase();
            for (E204866Customer c : customers) {
                if (c.getEmail().equalsIgnoreCase(normalizedEmail) && c.verifyPassword(password)) {
                    this.currentCustomer = c;
                    this.currentAdminUsername = null;
                    loadCurrentCustomerCart();
                    return c;
                }
            }
            throw new IllegalArgumentException("Invalid email address or password.");
        }

        public void resetCustomerPassword(String email, String nic, String newPassword, String confirmPassword) {
            if (!E204866Customer.isValidEmail(email) || !E204866Customer.isValidNic(nic)) {
                throw new IllegalArgumentException("Please provide a valid registered email and NIC.");
            }
            if (newPassword == null || !newPassword.equals(confirmPassword)) {
                throw new IllegalArgumentException("New password and confirmation do not match.");
            }
            for (E204866Customer c : customers) {
                if (c.getEmail().equalsIgnoreCase(email.trim()) && c.getNic().equalsIgnoreCase(nic.trim())) {
                    c.setPassword(newPassword);
                    dataStore.saveCustomers(customers);
                    return;
                }
            }
            throw new IllegalArgumentException("No customer account matches both the provided email and NIC.");
        }

        public void updateCustomerProfile(E204866Customer customer, String fullName,
                                          String contactNumber, String deliveryAddress) {
            if (customer == null) {
                throw new IllegalStateException("No customer is logged in.");
            }
            if (fullName == null || fullName.trim().isEmpty()) {
                throw new IllegalArgumentException("Full name is required.");
            }
            if (!E204866Customer.isValidSriLankanPhone(contactNumber)) {
                throw new IllegalArgumentException(
                        "Invalid Sri Lankan contact number. Example: 0771234567 or +94771234567.");
            }
            if (deliveryAddress == null || deliveryAddress.trim().isEmpty()) {
                throw new IllegalArgumentException("Delivery address is required.");
            }
            customer.setFullName(fullName);
            customer.setContactNumber(contactNumber);
            customer.setDeliveryAddress(deliveryAddress);
            dataStore.saveCustomers(customers);
        }

        public E204866Customer getCurrentCustomer() { return currentCustomer; }

        public void logout() {
            this.currentCustomer = null;
            this.currentAdminUsername = null;
            this.cart.clear();
        }

        public List<E204866Product> getAllProducts() {
            return Collections.unmodifiableList(products);
        }

        public E204866Product findProductById(String productId) {
            if (productId == null) return null;
            return productIndex.get(productId.trim().toUpperCase());
        }

        public List<E204866Product> searchProducts(String query, E204866Product.Category categoryFilter) {
            String q = query == null ? "" : query.trim().toLowerCase();
            List<E204866Product> results = new ArrayList<>();
            for (E204866Product p : products) {
                boolean matchesCategory = (categoryFilter == null || p.getCategory() == categoryFilter);
                boolean matchesQuery = q.isEmpty()
                        || p.getProductId().toLowerCase().contains(q)
                        || p.getName().toLowerCase().contains(q);
                if (matchesCategory && matchesQuery) results.add(p);
            }
            return results;
        }

        public E204866Product addProduct(String productId, String name, E204866Product.Category category,
                                          BigDecimal unitPrice, int stockQuantity) {
            if (productId == null || productId.trim().isEmpty()) {
                throw new IllegalArgumentException("Product ID is required.");
            }
            String normalizedId = productId.trim().toUpperCase();
            if (productIndex.containsKey(normalizedId)) {
                throw new IllegalArgumentException("Product ID '" + normalizedId + "' already exists.");
            }
            E204866Product product = new E204866Product(normalizedId, name, category, unitPrice, stockQuantity);
            products.add(product);
            productIndex.put(normalizedId, product);
            dataStore.saveProducts(products);
            return product;
        }

        public void updateProduct(String productId, String name, E204866Product.Category category,
                                  BigDecimal unitPrice, int stockQuantity) {
            E204866Product product = findProductById(productId);
            if (product == null) throw new IllegalArgumentException("Product not found: " + productId);
            new E204866Product(product.getProductId(), name, category, unitPrice, stockQuantity);
            product.setName(name);
            product.setCategory(category);
            product.setUnitPrice(unitPrice);
            product.setStockQuantity(stockQuantity);
            dataStore.saveProducts(products);
        }

        public void updateProductStock(String productId, int newQuantity) {
            E204866Product product = findProductById(productId);
            if (product == null) throw new IllegalArgumentException("Product not found: " + productId);
            product.setStockQuantity(newQuantity);
            dataStore.saveProducts(products);
        }

        public void removeProduct(String productId) {
            E204866Product product = findProductById(productId);
            if (product == null) throw new IllegalArgumentException("Product not found: " + productId);
            products.remove(product);
            productIndex.remove(product.getProductId());
            dataStore.saveProducts(products);
        }

        public List<E204866Customer> getAllCustomers() { return Collections.unmodifiableList(customers); }

        public E204866Customer findCustomerById(String customerId) {
            if (customerId == null) return null;
            for (E204866Customer c : customers) {
                if (c.getCustomerId().equals(customerId)) return c;
            }
            return null;
        }

        public List<E204866Customer> searchCustomers(String query) {
            String q = query == null ? "" : query.trim().toLowerCase();
            List<E204866Customer> results = new ArrayList<>();
            for (E204866Customer c : customers) {
                if (q.isEmpty()
                        || c.getFullName().toLowerCase().contains(q)
                        || c.getNic().toLowerCase().contains(q)
                        || c.getEmail().toLowerCase().contains(q)
                        || c.getCustomerId().toLowerCase().contains(q)) {
                    results.add(c);
                }
            }
            return results;
        }

        private void loadCurrentCustomerCart() {
            this.cart.clear();
            if (currentCustomer == null) return;
            Map<String, Integer> saved = dataStore.loadCartForCustomer(currentCustomer.getCustomerId());
            for (Map.Entry<String, Integer> entry : saved.entrySet()) {
                E204866Product p = findProductById(entry.getKey());
                if (p != null && p.isAvailableForPurchase()) {
                    int qty = Math.min(entry.getValue(), p.getStockQuantity());
                    if (qty > 0) this.cart.put(p.getProductId(), qty);
                }
            }
        }

        private void persistCurrentCart() {
            if (currentCustomer != null) {
                dataStore.saveCartForCustomer(currentCustomer.getCustomerId(), cart);
            }
        }

        public void addToCart(String productId, int quantity) {
            E204866Product product = findProductById(productId);
            if (product == null) throw new IllegalArgumentException("Product not found.");
            if (!product.isAvailableForPurchase()) {
                throw new IllegalStateException("Product '" + product.getName() + "' is Out of Stock.");
            }
            if (quantity <= 0) throw new IllegalArgumentException("Quantity must be at least 1.");
            int existingQty = cart.getOrDefault(product.getProductId(), 0);
            int newTotalQty = existingQty + quantity;
            if (newTotalQty > product.getStockQuantity()) {
                throw new IllegalStateException(
                        "Requested quantity (" + newTotalQty + ") exceeds available stock ("
                                + product.getStockQuantity() + ") for " + product.getName() + ".");
            }
            cart.put(product.getProductId(), newTotalQty);
            persistCurrentCart();
        }

        public void updateCartQuantity(String productId, int newQuantity) {
            E204866Product product = findProductById(productId);
            if (product == null) throw new IllegalArgumentException("Product not found.");
            if (newQuantity <= 0) {
                cart.remove(product.getProductId());
                persistCurrentCart();
                return;
            }
            if (newQuantity > product.getStockQuantity()) {
                throw new IllegalStateException(
                        "Requested quantity (" + newQuantity + ") exceeds available stock ("
                                + product.getStockQuantity() + ").");
            }
            cart.put(product.getProductId(), newQuantity);
            persistCurrentCart();
        }

        public void removeFromCart(String productId) {
            if (productId != null) {
                cart.remove(productId.trim().toUpperCase());
                persistCurrentCart();
            }
        }

        public void clearCart() {
            cart.clear();
            persistCurrentCart();
        }

        public Map<E204866Product, Integer> getCartItems() {
            Map<E204866Product, Integer> result = new LinkedHashMap<>();
            for (Map.Entry<String, Integer> entry : cart.entrySet()) {
                E204866Product p = findProductById(entry.getKey());
                if (p != null) result.put(p, entry.getValue());
            }
            return result;
        }

        public int getCartTotalUnits() {
            int total = 0;
            for (int qty : cart.values()) total += qty;
            return total;
        }

        public E204866Invoice.BillComponent previewCartBill() {
            Map<E204866Product, Integer> items = getCartItems();
            if (items.isEmpty()) return null;
            List<E204866DeliveryOrder.OrderItem> orderItems = new ArrayList<>();
            BigDecimal productTotal = BigDecimal.ZERO;
            for (Map.Entry<E204866Product, Integer> e : items.entrySet()) {
                E204866DeliveryOrder.OrderItem oi = new E204866DeliveryOrder.OrderItem(
                        e.getKey().getProductId(), e.getKey().getName(),
                        e.getKey().getCategory(), e.getKey().getUnitPrice(), e.getValue());
                orderItems.add(oi);
                productTotal = productTotal.add(oi.getLineTotal());
            }
            E204866Product.PricingStrategy strategy = E204866Product.PricingStrategy.resolveForItems(orderItems);
            return E204866BillDecorator.buildStandardBill(productTotal, strategy);
        }

        public E204866Product.PricingStrategy getCartPricingStrategy() {
            Map<E204866Product, Integer> items = getCartItems();
            if (items.isEmpty()) return null;
            List<E204866DeliveryOrder.OrderItem> orderItems = new ArrayList<>();
            for (Map.Entry<E204866Product, Integer> e : items.entrySet()) {
                orderItems.add(new E204866DeliveryOrder.OrderItem(
                        e.getKey().getProductId(), e.getKey().getName(),
                        e.getKey().getCategory(), e.getKey().getUnitPrice(), e.getValue()));
            }
            return E204866Product.PricingStrategy.resolveForItems(orderItems);
        }

        public E204866DeliveryOrder placeOrderFromCart(String deliveryAddress, LocalDate deliveryDate,
                                                         String deliveryTimeSlot) {
            if (currentCustomer == null) {
                throw new IllegalStateException("You must be logged in as a customer to place an order.");
            }
            if (cart.isEmpty()) {
                throw new IllegalStateException("Shopping cart is empty.");
            }

            // Snapshot stock before deduction to enable transactional rollback if saving fails
            Map<String, Integer> previousStocks = new HashMap<>();

            
            E204866OrderBuilder builder = new E204866OrderBuilder()
                    .setOrderId(generateOrderId())
                    .setCustomer(currentCustomer)
                    .setDeliveryAddress(deliveryAddress)
                    .setDeliveryDate(deliveryDate)
                    .setDeliveryTimeSlot(deliveryTimeSlot);

            for (Map.Entry<String, Integer> entry : cart.entrySet()) {
                E204866Product product = findProductById(entry.getKey());
                if (product == null) {
                    throw new IllegalStateException("Product " + entry.getKey() + " is no longer available.");
                }
                previousStocks.put(product.getProductId(), product.getStockQuantity());
                builder.addItem(product, entry.getValue());
            }

            E204866DeliveryOrder order = builder.build();

            try {
                for (E204866DeliveryOrder.OrderItem item : order.getItems()) {
                    E204866Product product = findProductById(item.getProductId());
                    product.reduceStock(item.getQuantity());
                }


                orders.add(0, order);
                dataStore.saveProducts(products);
                dataStore.saveOrders(orders);

                order.notifyObservers("Order " + order.getOrderId() + " has been Placed. Total: LKR "
                        + String.format("%,.2f", order.getFinalPayableAmount()));
                cart.clear();
                persistCurrentCart();
                return order;


            } catch (RuntimeException ex) {
                LOGGER.log(Level.SEVERE, "Order creation failed; rolling back stock.", ex);
                for (Map.Entry<String, Integer> snap : previousStocks.entrySet()) {
                    E204866Product p = findProductById(snap.getKey());
                    if (p != null) p.setStockQuantity(snap.getValue());
                }
                orders.remove(order);
                throw ex;
            }
        }

        private String generateOrderId() {
            return "ORD-" + String.format("%05d", orders.size() + 1) + "-" + (System.currentTimeMillis() % 10000);
        }

        public List<E204866DeliveryOrder> getAllOrders() { return Collections.unmodifiableList(orders); }

        public List<E204866DeliveryOrder> getOrdersForCustomer(String customerId) {
            List<E204866DeliveryOrder> result = new ArrayList<>();
            for (E204866DeliveryOrder o : orders) {
                if (o.getCustomerId().equals(customerId)) result.add(o);
            }
            return result;
        }

        public List<E204866DeliveryOrder> searchOrders(String query, E204866DeliveryOrder.OrderStatus statusFilter) {
            String q = query == null ? "" : query.trim().toLowerCase();
            List<E204866DeliveryOrder> results = new ArrayList<>();
            for (E204866DeliveryOrder o : orders) {
                boolean matchesStatus = (statusFilter == null || o.getStatus() == statusFilter);
                boolean matchesQuery = q.isEmpty()
                        || o.getOrderId().toLowerCase().contains(q)
                        || o.getCustomerName().toLowerCase().contains(q)
                        || o.getCustomerNic().toLowerCase().contains(q);
                if (matchesStatus && matchesQuery) results.add(o);
            }
            return results;
        }

        public void dispatchOrder(E204866DeliveryOrder order) {
            if (order == null) throw new IllegalArgumentException("Order cannot be null.");
            order.dispatchForDelivery();
            dataStore.saveOrders(orders);
        }

        public void deliverOrder(E204866DeliveryOrder order) {
            if (order == null) throw new IllegalArgumentException("Order cannot be null.");
            order.markDelivered();
            dataStore.saveOrders(orders);
        }

        public void cancelOrder(E204866DeliveryOrder order) {
            if (order == null) throw new IllegalArgumentException("Order cannot be null.");
            order.cancel();
            // Guard ensures stock is restored at most once even if cancelOrder is retried
            if (!order.isStockRestored()) {
                for (E204866DeliveryOrder.OrderItem item : order.getItems()) {
                    E204866Product p = findProductById(item.getProductId());
                    if (p != null) p.restoreStock(item.getQuantity());
                }
                order.markStockRestored();
                dataStore.saveProducts(products);
            }
            dataStore.saveOrders(orders);
        }

        public List<E204866Customer.NotificationRecord> getNotificationsForCustomer(String customerId) {
            List<E204866Customer.NotificationRecord> result = new ArrayList<>();
            for (E204866Customer.NotificationRecord n : notifications) {
                if (n.getCustomerId().equals(customerId)) result.add(n);
            }
            return result;
        }

        public int getUnreadNotificationCount(String customerId) {
            int count = 0;
            for (E204866Customer.NotificationRecord n : notifications) {
                if (n.getCustomerId().equals(customerId) && !n.isRead()) count++;
            }
            return count;
        }

        public void markNotificationsRead(String customerId) {
            boolean changed = false;
            for (E204866Customer.NotificationRecord n : notifications) {
                if (n.getCustomerId().equals(customerId) && !n.isRead()) {
                    n.setRead(true);
                    changed = true;
                }
            }
            if (changed) dataStore.saveNotifications(notifications);
        }

        public int countOrdersByStatus(E204866DeliveryOrder.OrderStatus status) {
            int count = 0;
            for (E204866DeliveryOrder o : orders) {
                if (o.getStatus() == status) count++;
            }
            return count;
        }

        public int countProductsByStockStatus(E204866Product.StockStatus status) {
            int count = 0;
            for (E204866Product p : products) {
                if (p.getStockStatus() == status) count++;
            }
            return count;
        }

        public int countProductsByCategory(E204866Product.Category category) {
            int count = 0;
            for (E204866Product p : products) {
                if (p.getCategory() == category) count++;
            }
            return count;
        }
    }
}
