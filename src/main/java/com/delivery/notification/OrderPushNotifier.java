package com.delivery.notification;

import com.delivery.common.util.Geo;
import com.delivery.config.FirebaseProperties;
import com.delivery.fleet.repository.DeliveryPersonRepository;
import com.delivery.notification.push.OrderPushEvent;
import com.delivery.notification.push.PushNotificationService;
import com.delivery.notification.push.PushNotificationService.PushMessage;
import com.delivery.order.model.OrderType;
import com.delivery.user.model.Role;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Firebase push notifications for order activity, sent after the commit on a background thread:
 * <ul>
 *     <li><b>customer</b> - every status change, rider assigned, "ready to receive" when the rider is at the door;</li>
 *     <li><b>delivery person</b> - "ready to pick up" when the store packed / the restaurant finished the order,
 *         new delivery requests (free riders near the store), cancellations of their order;</li>
 *     <li><b>store / restaurant</b> - new orders, rider assigned / picked up, delivered, cancelled, failed;</li>
 *     <li><b>admins</b> - every activity.</li>
 * </ul>
 * Every push carries data {@code type, audience, orderId, orderNumber, orderType, status} for deep links.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderPushNotifier {

    private final PushNotificationService push;
    private final DeliveryPersonRepository riderRepository;
    private final FirebaseProperties properties;

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onOrderActivity(OrderPushEvent e) {
        if (!push.isReady()) {
            log.debug("Push skipped (Firebase not ready): order={} activity={}", e.orderNumber(), e.activity());
            return;
        }
        try {
            switch (e.activity()) {
                case STATUS_CHANGED -> statusChanged(e);
                case RIDER_ASSIGNED -> riderAssigned(e);
                case RIDER_ARRIVED -> riderArrived(e);
            }
        } catch (RuntimeException ex) {
            log.warn("Order push failed: order={} activity={} error={}", e.orderNumber(), e.activity(), ex.getMessage());
        }
    }

    // ---------------------------------------------------------------- activities

    private void statusChanged(OrderPushEvent e) {
        boolean food = e.orderType() == OrderType.FOOD;
        String merchant = merchant(e);
        String no = "#" + e.orderNumber();
        String reason = e.reason() == null || e.reason().isBlank() ? "" : " Reason: " + e.reason();
        switch (e.status()) {
            case "PLACED" -> {
                customer(e, "Order placed", "Your order " + no + " has been placed with " + merchant + ".");
                merchantPush(e, "New order " + no, "New " + (food ? "food" : "grocery") + " order of "
                        + money(e.totalAmount()) + " (" + label(e.paymentMethod()) + "). Please accept it.");
            }
            case "ACCEPTED" -> {
                customer(e, "Order accepted", merchant + (food ? " is preparing your food." : " is packing your order."));
                if (e.riderUserId() == null) {
                    nearbyRiders(e, "New delivery request", "Pickup at " + merchant + " - order " + no + ".");
                }
            }
            case "PACKED", "READY" -> {
                customer(e, food ? "Food is ready" : "Order packed",
                        "Your order " + no + " is ready and waiting for the delivery partner.");
                if (e.riderUserId() != null) {
                    rider(e, "Ready to pick up", "Order " + no + " is ready for pickup at " + merchant + ".");
                } else {
                    nearbyRiders(e, "Ready to pick up - delivery request",
                            "Order " + no + " is ready for pickup at " + merchant + ". Accept it now.");
                }
            }
            case "OUT_FOR_DELIVERY" -> {
                customer(e, "Order on the way", (e.riderName() == null ? "Your delivery partner" : e.riderName())
                        + " picked up your order " + no + ". Keep your delivery code ready.");
                merchantPush(e, "Order picked up", "Order " + no + " was picked up by the delivery partner.");
            }
            case "DELIVERED" -> {
                customer(e, "Order delivered", "Your order " + no + " has been delivered. Enjoy!");
                merchantPush(e, "Order delivered", "Order " + no + " was delivered to the customer.");
                rider(e, "Delivery completed", "Order " + no + " marked as delivered. Great job!");
            }
            case "DELIVERY_FAILED" -> {
                customer(e, "Delivery failed", "We could not deliver your order " + no + "." + reason);
                merchantPush(e, "Delivery failed", "Order " + no + " could not be delivered." + reason);
            }
            case "CANCELLED" -> {
                customer(e, "Order cancelled", "Your order " + no + " has been cancelled." + reason);
                if (!"STORE".equals(e.cancelledBy()) && !"VENDOR".equals(e.cancelledBy())) {
                    merchantPush(e, "Order cancelled", "Order " + no + " was cancelled. Do not prepare / pack it."
                            + reason);
                }
                rider(e, "Order cancelled", "Order " + no + " was cancelled. Do not pick it up.");
            }
            default -> customer(e, "Order update", "Your order " + no + " is now "
                    + OrderEmailNotifier.statusLabel(e.status()) + ".");
        }
        admins(e, "Order " + no + ": " + OrderEmailNotifier.statusLabel(e.status()),
                (food ? "Food" : "Grocery") + " order at " + merchant + " for " + nz(e.customerName()) + " ("
                        + money(e.totalAmount()) + ") is now " + OrderEmailNotifier.statusLabel(e.status()) + "."
                        + reason);
    }

    private void riderAssigned(OrderPushEvent e) {
        String no = "#" + e.orderNumber();
        String riderName = e.riderName() == null ? "A delivery partner" : e.riderName();
        customer(e, "Delivery partner assigned", riderName + " will deliver your order " + no + ".");
        merchantPush(e, "Delivery partner assigned", riderName + " will pick up order " + no + ".");
        admins(e, "Rider assigned " + no, riderName + " accepted the delivery of order " + no + " at " + merchant(e)
                + ".");
    }

    private void riderArrived(OrderPushEvent e) {
        String no = "#" + e.orderNumber();
        String riderName = e.riderName() == null ? "Your delivery partner" : e.riderName();
        customer(e, "Ready to receive", riderName + " has arrived with your order " + no
                + ". Share your delivery code to receive it.");
        admins(e, "Rider arrived " + no, riderName + " reached the customer for order " + no + ".");
    }

    // ---------------------------------------------------------------- audiences

    private void customer(OrderPushEvent e, String title, String body) {
        if (e.customerUserId() != null) {
            push.sendToUsers(List.of(e.customerUserId()), message(e, "CUSTOMER", title, body));
        }
    }

    private void rider(OrderPushEvent e, String title, String body) {
        if (e.riderUserId() != null) {
            push.sendToUsers(List.of(e.riderUserId()), message(e, "DELIVERY_PERSON", title, body));
        }
    }

    private void merchantPush(OrderPushEvent e, String title, String body) {
        if (e.merchantUserId() != null) {
            push.sendToUsers(List.of(e.merchantUserId()), message(e,
                    e.orderType() == OrderType.FOOD ? "FOOD_VENDOR" : "FULFILMENT_CENTER", title, body));
        }
    }

    private void admins(OrderPushEvent e, String title, String body) {
        push.sendToRole(Role.ADMIN, message(e, "ADMIN", title, body));
    }

    /** Free (ONLINE) approved riders within the configured radius of the store / restaurant. */
    private void nearbyRiders(OrderPushEvent e, String title, String body) {
        if (e.merchantLatitude() == null || e.merchantLongitude() == null) {
            return;
        }
        double lat = e.merchantLatitude().doubleValue();
        double lon = e.merchantLongitude().doubleValue();
        double radius = properties.riderRequestRadiusKm();
        Geo.BoundingBox box = Geo.BoundingBox.around(lat, lon, radius);
        List<UUID> riders = riderRepository.findOnlineRidersIn(box.minLatitude(), box.maxLatitude(),
                        box.minLongitude(), box.maxLongitude(), PageRequest.of(0, 200)).stream()
                .filter(r -> r[1] != null && r[2] != null && Geo.distanceKm(lat, lon,
                        ((BigDecimal) r[1]).doubleValue(), ((BigDecimal) r[2]).doubleValue()) <= radius)
                .limit(properties.maxRidersPerRequest())
                .map(r -> (UUID) r[0])
                .toList();
        if (!riders.isEmpty()) {
            Map<String, String> data = new LinkedHashMap<>(message(e, "DELIVERY_PERSON", title, body).data());
            data.put("type", "DELIVERY_REQUEST");
            push.sendToUsers(riders, new PushMessage(title, body, data));
            log.info("Delivery request pushed to {} nearby rider(s): order={}", riders.size(), e.orderNumber());
        }
    }

    // ---------------------------------------------------------------- helpers

    private static PushMessage message(OrderPushEvent e, String audience, String title, String body) {
        Map<String, String> data = new LinkedHashMap<>();
        data.put("type", e.activity() == OrderPushEvent.Activity.STATUS_CHANGED ? "ORDER_STATUS" : e.activity().name());
        data.put("audience", audience);
        data.put("orderId", String.valueOf(e.orderId()));
        data.put("orderNumber", nz(e.orderNumber()));
        data.put("orderType", e.orderType().name());
        data.put("status", nz(e.status()));
        return new PushMessage(title, body, data);
    }

    private static String merchant(OrderPushEvent e) {
        return e.merchantName() == null || e.merchantName().isBlank()
                ? (e.orderType() == OrderType.FOOD ? "the restaurant" : "the store") : e.merchantName();
    }

    private static String money(BigDecimal amount) {
        return amount == null ? "" : "Rs." + amount.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private static String label(String enumName) {
        return enumName == null ? "" : enumName.replace('_', ' ').toLowerCase();
    }

    private static String nz(String value) {
        return value == null ? "" : value;
    }
}

