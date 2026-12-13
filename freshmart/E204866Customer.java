package freshmart;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Domain entity representing a registered FreshMart customer.
 * Implements E204866OrderObserver to receive automatic order status notifications.
 * Passwords are never stored in plaintext; salted SHA-256 hashing is used.
 */
public class E204866Customer implements E204866DeliveryOrder.OrderObserver {

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");
    // Supports old Sri Lankan NIC (9 digits + V/X) and new 12-digit NIC
    private static final Pattern NIC_PATTERN =
            Pattern.compile("^(\\d{9}[VvXx]|\\d{12})$");
    // Supports Sri Lankan phone formats: 07XXXXXXXX, +947XXXXXXXX, 011XXXXXXX, etc.
    private static final Pattern SL_PHONE_PATTERN =
            Pattern.compile("^(\\+94|0)?[1-9]\\d{8}$");

    private String customerId;
    private String nic;
    private String fullName;
    private String contactNumber;
    private String deliveryAddress;
    private String email;
    private String passwordHash;
    private String passwordSalt;
    private String createdAt;

    /** Transient in-session notification listener (e.g. persistence/UI hook). */
    private transient NotificationListener notificationListener;

    public interface NotificationListener {
        void onNotificationRecorded(NotificationRecord record);
    }

    /** Notification record persisted in data/notifications.txt. */
    public static class NotificationRecord {
        private String notificationId;
        private String customerId;
        private String orderId;
        private String status;
        private String message;
        private String timestamp;
        private boolean read;

        protected NotificationRecord() {
        }

        public NotificationRecord(String notificationId, String customerId, String orderId,
                                  String status, String message) {
            this(notificationId, customerId, orderId, status, message,
                    LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")), false);
        }

        public NotificationRecord(String notificationId, String customerId, String orderId,
                                  String status, String message, String timestamp, boolean read) {
            this.notificationId = notificationId;
            this.customerId = customerId;
            this.orderId = orderId;
            this.status = status;
            this.message = message;
            this.timestamp = timestamp;
            this.read = read;
        }

        public String getNotificationId() {
            return notificationId;
        }

        public String getCustomerId() {
            return customerId;
        }

        public String getOrderId() {
            return orderId;
        }

        public String getStatus() {
            return status;
        }

        public String getMessage() {
            return message;
        }

        public String getTimestamp() {
            return timestamp;
        }

        public boolean isRead() {
            return read;
        }

        public void setRead(boolean read) {
            this.read = read;
        }
    }

    /** Reconstructs a persisted customer record from text-file fields without re-hashing the password. */
    static E204866Customer fromPersistedFields(String customerId, String nic, String fullName,
                                               String contactNumber, String deliveryAddress,
                                               String email, String passwordHash,
                                               String passwordSalt, String createdAt) {
        E204866Customer c = new E204866Customer();
        c.customerId = customerId;
        c.nic = nic;
        c.fullName = fullName;
        c.contactNumber = contactNumber;
        c.deliveryAddress = deliveryAddress;
        c.email = email;
        c.passwordHash = passwordHash;
        c.passwordSalt = passwordSalt;
        c.createdAt = createdAt;
        return c;
    }

    /** No-arg constructor. */
    protected E204866Customer() {
    }

    public E204866Customer(String customerId, String nic, String fullName,
                           String contactNumber, String deliveryAddress,
                           String email, String rawPassword) {
        setCustomerId(customerId);
        setNic(nic);
        setFullName(fullName);
        setContactNumber(contactNumber);
        setDeliveryAddress(deliveryAddress);
        setEmail(email);
        setPassword(rawPassword);
        this.createdAt = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
    }

    @Override
    public void onOrderStatusChanged(E204866DeliveryOrder order, String eventMessage) {
        if (order == null || !Objects.equals(this.customerId, order.getCustomerId())) {
            return;
        }
        if (notificationListener != null) {
            String notifId = "NTF-" + System.currentTimeMillis() + "-" + (int) (Math.random() * 1000);
            NotificationRecord record = new NotificationRecord(
                    notifId,
                    this.customerId,
                    order.getOrderId(),
                    order.getStatus().getDisplayName(),
                    eventMessage
            );
            notificationListener.onNotificationRecorded(record);
        }
    }

    public void setNotificationListener(NotificationListener notificationListener) {
        this.notificationListener = notificationListener;
    }

    // --- Validation & Security Helpers ---

    public static boolean isValidEmail(String email) {
        return email != null && EMAIL_PATTERN.matcher(email.trim()).matches();
    }

    public static boolean isValidNic(String nic) {
        return nic != null && NIC_PATTERN.matcher(nic.trim()).matches();
    }

    public static boolean isValidSriLankanPhone(String phone) {
        if (phone == null) return false;
        String normalized = phone.trim().replaceAll("[\\s-]", "");
        return SL_PHONE_PATTERN.matcher(normalized).matches();
    }

    public static boolean isStrongPassword(String password) {
        if (password == null || password.length() < 6) {
            return false;
        }
        boolean hasLetter = false;
        boolean hasDigit = false;
        for (char c : password.toCharArray()) {
            if (Character.isLetter(c)) hasLetter = true;
            if (Character.isDigit(c)) hasDigit = true;
        }
        return hasLetter && hasDigit;
    }

    public static String generateSalt() {
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        return Base64.getEncoder().encodeToString(salt);
    }

    public static String hashPassword(String rawPassword, String salt) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            md.update(Base64.getDecoder().decode(salt));
            byte[] hashed = md.digest(rawPassword.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(hashed);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", e);
        }
    }

    public boolean verifyPassword(String rawPassword) {
        if (rawPassword == null || passwordSalt == null || passwordHash == null) {
            return false;
        }
        String candidateHash = hashPassword(rawPassword, passwordSalt);
        // Use constant-time comparison to prevent timing side-channel attacks
        return MessageDigest.isEqual(
                candidateHash.getBytes(StandardCharsets.UTF_8),
                passwordHash.getBytes(StandardCharsets.UTF_8)
        );
    }

    public void setPassword(String rawPassword) {
        if (!isStrongPassword(rawPassword)) {
            throw new IllegalArgumentException(
                    "Password must be at least 6 characters and include both letters and numbers.");
        }
        this.passwordSalt = generateSalt();
        this.passwordHash = hashPassword(rawPassword, this.passwordSalt);
    }

    // --- Getters & Controlled Setters ---

    public String getCustomerId() {
        return customerId;
    }

    public void setCustomerId(String customerId) {
        if (customerId == null || customerId.trim().isEmpty()) {
            throw new IllegalArgumentException("Customer ID is required.");
        }
        this.customerId = customerId.trim();
    }

    public String getNic() {
        return nic;
    }

    public void setNic(String nic) {
        if (!isValidNic(nic)) {
            throw new IllegalArgumentException(
                    "Invalid NIC format. Use 9 digits + V/X (e.g. 991234567V) or 12 digits (e.g. 199912345678).");
        }
        this.nic = nic.trim().toUpperCase();
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        if (fullName == null || fullName.trim().isEmpty()) {
            throw new IllegalArgumentException("Full name is required.");
        }
        this.fullName = fullName.trim();
    }

    public String getContactNumber() {
        return contactNumber;
    }

    public void setContactNumber(String contactNumber) {
        if (!isValidSriLankanPhone(contactNumber)) {
            throw new IllegalArgumentException(
                    "Invalid Sri Lankan contact number. Example: 0771234567 or +94771234567.");
        }
        this.contactNumber = contactNumber.trim().replaceAll("[\\s-]", "");
    }

    public String getDeliveryAddress() {
        return deliveryAddress;
    }

    public void setDeliveryAddress(String deliveryAddress) {
        if (deliveryAddress == null || deliveryAddress.trim().isEmpty()) {
            throw new IllegalArgumentException("Delivery address is required.");
        }
        this.deliveryAddress = deliveryAddress.trim();
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        if (!isValidEmail(email)) {
            throw new IllegalArgumentException("Invalid email address format.");
        }
        this.email = email.trim().toLowerCase();
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public String getPasswordSalt() {
        return passwordSalt;
    }

    public String getCreatedAt() {
        return createdAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof E204866Customer that)) return false;
        return Objects.equals(customerId, that.customerId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(customerId);
    }

    @Override
    public String toString() {
        return fullName + " (" + nic + ")";
    }
}
