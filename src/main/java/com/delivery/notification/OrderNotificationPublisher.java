package com.delivery.notification;

import com.delivery.customer.model.Customer;
import com.delivery.fleet.model.DeliveryPerson;
import com.delivery.notification.push.OrderPushEvent;
import com.delivery.order.model.FoodOrder;
import com.delivery.order.model.FoodOrderStatus;
import com.delivery.order.model.GroceryOrder;
import com.delivery.order.model.GroceryOrderStatus;
import com.delivery.order.model.OrderType;
import com.delivery.user.model.User;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Turns order status changes into {@link OrderStatusChangedEvent}s. Call it right after the new status was set,
 * inside the transaction (it reads lazy associations). E-mails are sent only after the commit, see
 * {@link OrderEmailNotifier}. Unpaid online orders ({@code PAYMENT_PENDING}) never trigger a notification.
 */
@Component
@RequiredArgsConstructor
public class OrderNotificationPublisher {

    private final ApplicationEventPublisher events;

    public void statusChanged(GroceryOrder order) {
        if (order.getStatus() == GroceryOrderStatus.PAYMENT_PENDING) {
            return;
        }
        String reason = order.getStatus() == GroceryOrderStatus.CANCELLED ? order.getCancelReason()
                : order.getStatus() == GroceryOrderStatus.DELIVERY_FAILED ? order.getDeliveryFailureReason() : null;
        User user = userOf(order.getCustomer());
        events.publishEvent(new OrderStatusChangedEvent(
                OrderType.GROCERY,
                order.getId(),
                order.getOrderNumber(),
                order.getStatus().name(),
                order.getDeliveryName() != null ? order.getDeliveryName() : user == null ? null : user.getFullName(),
                user == null ? null : user.getEmail(),
                order.getDeliveryPhone(),
                order.getCenter() == null ? null : order.getCenter().getCenterName(),
                order.getTotalAmount(),
                order.getItemCount(),
                name(order.getPaymentMethod()),
                name(order.getPaymentStatus()),
                address(order.getAddressLine1(), order.getAddressLine2(), order.getLandmark(), order.getCity(),
                        order.getState(), order.getPostalCode()),
                reason,
                Instant.now(),
                order.getDeliveredAt()));
        events.publishEvent(push(OrderPushEvent.Activity.STATUS_CHANGED, order));
    }

    public void statusChanged(FoodOrder order) {
        if (order.getStatus() == FoodOrderStatus.PAYMENT_PENDING) {
            return;
        }
        String reason = order.getStatus() == FoodOrderStatus.CANCELLED ? order.getCancelReason()
                : order.getStatus() == FoodOrderStatus.DELIVERY_FAILED ? order.getDeliveryFailureReason() : null;
        User user = userOf(order.getCustomer());
        events.publishEvent(new OrderStatusChangedEvent(
                OrderType.FOOD,
                order.getId(),
                order.getOrderNumber(),
                order.getStatus().name(),
                order.getDeliveryName() != null ? order.getDeliveryName() : user == null ? null : user.getFullName(),
                user == null ? null : user.getEmail(),
                order.getDeliveryPhone(),
                order.getVendor() == null ? null : order.getVendor().getOutletName(),
                order.getTotalAmount(),
                order.getItemCount(),
                name(order.getPaymentMethod()),
                name(order.getPaymentStatus()),
                address(order.getAddressLine1(), order.getAddressLine2(), order.getLandmark(), order.getCity(),
                        order.getState(), order.getPostalCode()),
                reason,
                Instant.now(),
                order.getDeliveredAt()));
        events.publishEvent(push(OrderPushEvent.Activity.STATUS_CHANGED, order));
    }

    private static User userOf(Customer customer) {
        return customer == null ? null : customer.getUser();
    }

    // ---------------------------------------------------------------- push notifications

    /** Rider accepted the delivery (customer / store / admins are told who delivers). */
    public void riderAssigned(GroceryOrder order) {
        events.publishEvent(push(OrderPushEvent.Activity.RIDER_ASSIGNED, order));
    }

    public void riderAssigned(FoodOrder order) {
        events.publishEvent(push(OrderPushEvent.Activity.RIDER_ASSIGNED, order));
    }

    /** Rider reached the customer's address: "ready to receive". */
    public void riderArrived(GroceryOrder order) {
        events.publishEvent(push(OrderPushEvent.Activity.RIDER_ARRIVED, order));
    }

    public void riderArrived(FoodOrder order) {
        events.publishEvent(push(OrderPushEvent.Activity.RIDER_ARRIVED, order));
    }

    private static OrderPushEvent push(OrderPushEvent.Activity activity, GroceryOrder o) {
        DeliveryPerson rider = o.getDeliveryPerson();
        User customer = userOf(o.getCustomer());
        return new OrderPushEvent(activity, OrderType.GROCERY, o.getId(), o.getOrderNumber(), o.getStatus().name(),
                customer == null ? null : customer.getId(), o.getDeliveryName(),
                rider == null ? null : rider.getUser().getId(), rider == null ? null : rider.getUser().getFullName(),
                o.getCenter().getUser().getId(), o.getCenter().getCenterName(),
                o.getCenter().getLatitude(), o.getCenter().getLongitude(), o.getTotalAmount(),
                name(o.getPaymentMethod()), name(o.getCancelledBy()),
                o.getStatus() == GroceryOrderStatus.CANCELLED ? o.getCancelReason()
                        : o.getStatus() == GroceryOrderStatus.DELIVERY_FAILED ? o.getDeliveryFailureReason() : null);
    }

    private static OrderPushEvent push(OrderPushEvent.Activity activity, FoodOrder o) {
        DeliveryPerson rider = o.getDeliveryPerson();
        User customer = userOf(o.getCustomer());
        return new OrderPushEvent(activity, OrderType.FOOD, o.getId(), o.getOrderNumber(), o.getStatus().name(),
                customer == null ? null : customer.getId(), o.getDeliveryName(),
                rider == null ? null : rider.getUser().getId(), rider == null ? null : rider.getUser().getFullName(),
                o.getVendor().getUser().getId(), o.getVendor().getOutletName(),
                o.getVendor().getLatitude(), o.getVendor().getLongitude(), o.getTotalAmount(),
                name(o.getPaymentMethod()), name(o.getCancelledBy()),
                o.getStatus() == FoodOrderStatus.CANCELLED ? o.getCancelReason()
                        : o.getStatus() == FoodOrderStatus.DELIVERY_FAILED ? o.getDeliveryFailureReason() : null);
    }

    private static String name(Enum<?> value) {
        return value == null ? null : value.name();
    }

    private static String address(String... parts) {
        return Stream.of(parts).filter(Objects::nonNull).map(String::trim).filter(s -> !s.isEmpty())
                .collect(Collectors.joining(", "));
    }
}

