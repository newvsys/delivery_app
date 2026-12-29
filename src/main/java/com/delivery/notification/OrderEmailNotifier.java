package com.delivery.notification;

import com.delivery.config.EmailNotificationProperties;
import com.delivery.notification.Msg91EmailClient.EmailRecipient;
import com.delivery.order.model.OrderType;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Sends order e-mails through MSG91 once the status change is committed:
 * <ul>
 *     <li>customer: "order status updated" mail for every status, "order delivered" confirmation on delivery;</li>
 *     <li>admins ({@code app.email.admin-recipients}): a copy of every update / delivery confirmation.</li>
 * </ul>
 * Runs asynchronously, so a slow / failing mail provider never delays or breaks the order flow.
 * <p>
 * Template variables (use them as {@code ##variable##} in the MSG91 templates):
 * {@code customer_name, order_id, order_type, order_status, status, message, merchant_name, amount, item_count,
 * payment_method, payment_status, delivery_address, delivery_date, reason, updated_at, customer_email,
 * customer_phone}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderEmailNotifier {

    private static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a");

    private final EmailNotificationProperties properties;
    private final Msg91EmailClient emailClient;

    @PostConstruct
    void logConfiguration() {
        if (!properties.enabled()) {
            log.info("Order e-mails disabled (app.email.enabled=false)");
        } else if (!properties.isConfigured()) {
            log.warn("Order e-mails enabled but MSG91 e-mail is not fully configured "
                    + "(auth key / domain / from e-mail missing); no e-mails will be sent");
        } else if (properties.adminEmails().isEmpty()) {
            log.warn("Order e-mails: no admin recipients configured (app.email.admin-recipients)");
        }
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onStatusChanged(OrderStatusChangedEvent event) {
        if (!properties.enabled() || !properties.isConfigured()) {
            log.debug("Order e-mail skipped (disabled / not configured): order={} status={}",
                    event.orderNumber(), event.status());
            return;
        }
        try {
            Map<String, String> variables = variables(event);
            sendToCustomer(event, variables);
            sendToAdmins(event, variables);
        } catch (RuntimeException ex) {
            log.warn("Order e-mail failed: order={} status={} error={}", event.orderNumber(), event.status(),
                    ex.getMessage());
        }
    }

    private void sendToCustomer(OrderStatusChangedEvent event, Map<String, String> variables) {
        if (event.customerEmail() == null || event.customerEmail().isBlank()) {
            log.debug("No customer e-mail for order {}", event.orderNumber());
            return;
        }
        boolean sent = emailClient.send(properties.customerTemplate(event.isDelivered()),
                List.of(new EmailRecipient(event.customerEmail(), event.customerName())), variables);
        log.info("Customer order e-mail {}: order={} status={}", sent ? "sent" : "NOT sent", event.orderNumber(),
                event.status());
    }

    private void sendToAdmins(OrderStatusChangedEvent event, Map<String, String> variables) {
        List<String> admins = properties.adminEmails();
        if (admins.isEmpty()) {
            return;
        }
        Map<String, String> adminVariables = new LinkedHashMap<>(variables);
        adminVariables.put("message", adminMessage(event));
        boolean sent = emailClient.send(properties.adminTemplate(event.isDelivered()),
                admins.stream().map(email -> new EmailRecipient(email, "Admin")).toList(), adminVariables);
        log.info("Admin order e-mail {}: order={} status={} recipients={}", sent ? "sent" : "NOT sent",
                event.orderNumber(), event.status(), admins.size());
    }

    // ---------------------------------------------------------------- template variables

    static Map<String, String> variables(OrderStatusChangedEvent event) {
        Map<String, String> v = new LinkedHashMap<>();
        v.put("customer_name", nullToEmpty(event.customerName()));
        v.put("order_id", nullToEmpty(event.orderNumber()));
        v.put("order_type", event.orderType() == OrderType.FOOD ? "Food" : "Grocery");
        v.put("order_status", statusLabel(event.status()));
        v.put("status", nullToEmpty(event.status()));
        v.put("message", customerMessage(event));
        v.put("merchant_name", nullToEmpty(event.merchantName()));
        v.put("amount", money(event.totalAmount()));
        v.put("item_count", String.valueOf(event.itemCount()));
        v.put("payment_method", label(event.paymentMethod()));
        v.put("payment_status", label(event.paymentStatus()));
        v.put("delivery_address", nullToEmpty(event.deliveryAddress()));
        v.put("delivery_date", format(event.deliveredAt()));
        v.put("reason", nullToEmpty(event.reason()));
        v.put("updated_at", format(event.changedAt()));
        v.put("customer_email", nullToEmpty(event.customerEmail()));
        v.put("customer_phone", nullToEmpty(event.customerPhone()));
        return v;
    }

    static String customerMessage(OrderStatusChangedEvent event) {
        boolean food = event.orderType() == OrderType.FOOD;
        String merchant = event.merchantName() == null || event.merchantName().isBlank()
                ? (food ? "the restaurant" : "the store") : event.merchantName();
        String reason = event.reason() == null || event.reason().isBlank() ? "" : " Reason: " + event.reason() + ".";
        return switch (event.status()) {
            case "PLACED" -> "Your order has been placed and sent to " + merchant + ".";
            case "ACCEPTED" -> merchant + " has accepted your order and is "
                    + (food ? "preparing your food." : "packing your items.");
            case "PACKED" -> "Your order is packed and waiting for the delivery partner.";
            case "READY" -> "Your food is ready and waiting for the delivery partner.";
            case "OUT_FOR_DELIVERY" -> "Your order is on the way. Share your delivery code with the delivery "
                    + "partner only at your doorstep.";
            case "DELIVERED" -> "Your order has been delivered" + (event.deliveredAt() == null ? ""
                    : " on " + format(event.deliveredAt())) + ". Thank you for ordering with us!";
            case "DELIVERY_FAILED" -> "We could not deliver your order." + reason
                    + refundNote(event.paymentStatus());
            case "CANCELLED" -> "Your order has been cancelled." + reason + refundNote(event.paymentStatus());
            default -> "Your order status is now " + statusLabel(event.status()) + ".";
        };
    }

    static String adminMessage(OrderStatusChangedEvent event) {
        String text = (event.orderType() == OrderType.FOOD ? "Food" : "Grocery") + " order " + event.orderNumber()
                + (event.merchantName() == null ? "" : " at " + event.merchantName())
                + " for " + nullToEmpty(event.customerName())
                + " (" + money(event.totalAmount()) + ", " + label(event.paymentMethod()) + ") is now "
                + statusLabel(event.status()) + ".";
        return event.reason() == null || event.reason().isBlank() ? text : text + " Reason: " + event.reason() + ".";
    }

    private static String refundNote(String paymentStatus) {
        if ("REFUNDED".equals(paymentStatus)) {
            return " Your payment has been refunded and will reach your account in 5-7 business days.";
        }
        if ("REFUND_PENDING".equals(paymentStatus)) {
            return " Your refund is being processed.";
        }
        return "";
    }

    static String statusLabel(String status) {
        if (status == null) {
            return "";
        }
        return switch (status) {
            case "PLACED" -> "Order Placed";
            case "ACCEPTED" -> "Order Accepted";
            case "PACKED" -> "Packed";
            case "READY" -> "Ready for Pickup";
            case "OUT_FOR_DELIVERY" -> "Out for Delivery";
            case "DELIVERED" -> "Delivered";
            case "DELIVERY_FAILED" -> "Delivery Failed";
            case "CANCELLED" -> "Cancelled";
            default -> label(status);
        };
    }

    /** CASH_ON_DELIVERY -> Cash On Delivery. */
    private static String label(String enumName) {
        if (enumName == null || enumName.isBlank()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (String word : enumName.toLowerCase().split("_")) {
            if (!word.isEmpty()) {
                sb.append(sb.isEmpty() ? "" : " ").append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
            }
        }
        return sb.toString();
    }

    private static String money(BigDecimal amount) {
        return amount == null ? "" : "\u20B9" + amount.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private static String format(Instant instant) {
        return instant == null ? "" : DATE_TIME.format(instant.atZone(ZONE));
    }

    private static String nullToEmpty(String value) {
        return value != null ? value : "";
    }
}

