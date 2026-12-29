package com.delivery.notification;

import com.delivery.common.exception.ApiException;
import com.delivery.common.exception.ErrorCode;
import com.delivery.config.FirebaseProperties;
import com.delivery.notification.dto.AdminOrderPushRequest;
import com.delivery.notification.dto.AdminOrderPushRequest.Audience;
import com.delivery.notification.dto.AdminPushRequest;
import com.delivery.notification.dto.PushSendResponse;
import com.delivery.notification.dto.PushSettingsResponse;
import com.delivery.notification.push.PushNotificationService;
import com.delivery.notification.push.PushNotificationService.PushMessage;
import com.delivery.order.model.FoodOrder;
import com.delivery.order.model.GroceryOrder;
import com.delivery.order.model.OrderType;
import com.delivery.order.repository.FoodOrderRepository;
import com.delivery.order.repository.GroceryOrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Admin push notifications (Firebase): settings, custom messages and order information. */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminPushService {

    private final PushNotificationService push;
    private final FirebaseProperties properties;
    private final GroceryOrderRepository groceryRepository;
    private final FoodOrderRepository foodRepository;

    public PushSettingsResponse settings() {
        return new PushSettingsResponse(properties.enabled(), push.isReady(), properties.riderRequestRadiusKm(),
                properties.maxRidersPerRequest());
    }

    /** Custom announcement / information to users or to every user of a role. */
    public PushSendResponse send(UUID adminId, AdminPushRequest request) {
        requireReady();
        boolean hasUsers = request.userIds() != null && !request.userIds().isEmpty();
        if (hasUsers == (request.role() != null)) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "Send either userIds or role (exactly one).");
        }
        Map<String, String> data = new LinkedHashMap<>(request.data() == null ? Map.of() : request.data());
        data.putIfAbsent("type", "ADMIN_MESSAGE");
        PushMessage message = new PushMessage(request.title().trim(), request.body().trim(), data);
        int devices = hasUsers ? push.sendToUsers(request.userIds(), message) : push.sendToRole(request.role(), message);
        log.info("Admin push sent: adminId={} target={} devices={}", adminId,
                hasUsers ? request.userIds().size() + " user(s)" : request.role(), devices);
        return new PushSendResponse(devices);
    }

    /** Information about an order to its customer / rider / store or restaurant. */
    @Transactional(readOnly = true)
    public PushSendResponse sendOrderMessage(UUID adminId, OrderType orderType, UUID orderId,
                                             AdminOrderPushRequest request) {
        requireReady();
        UUID customer;
        UUID rider;
        UUID merchant;
        String orderNumber;
        String status;
        if (orderType == OrderType.FOOD) {
            FoodOrder o = foodRepository.findById(orderId).orElseThrow(() -> new ApiException(ErrorCode.ORDER_NOT_FOUND));
            customer = o.getCustomer().getUser().getId();
            rider = o.getDeliveryPerson() == null ? null : o.getDeliveryPerson().getUser().getId();
            merchant = o.getVendor().getUser().getId();
            orderNumber = o.getOrderNumber();
            status = o.getStatus().name();
        } else {
            GroceryOrder o = groceryRepository.findById(orderId)
                    .orElseThrow(() -> new ApiException(ErrorCode.ORDER_NOT_FOUND));
            customer = o.getCustomer().getUser().getId();
            rider = o.getDeliveryPerson() == null ? null : o.getDeliveryPerson().getUser().getId();
            merchant = o.getCenter().getUser().getId();
            orderNumber = o.getOrderNumber();
            status = o.getStatus().name();
        }
        List<UUID> targets = new ArrayList<>();
        if (request.audiences().contains(Audience.CUSTOMER)) {
            targets.add(customer);
        }
        if (request.audiences().contains(Audience.DELIVERY_PERSON) && rider != null) {
            targets.add(rider);
        }
        if (request.audiences().contains(Audience.MERCHANT)) {
            targets.add(merchant);
        }
        Map<String, String> data = new LinkedHashMap<>();
        data.put("type", "ORDER_MESSAGE");
        data.put("orderId", orderId.toString());
        data.put("orderNumber", orderNumber);
        data.put("orderType", orderType.name());
        data.put("status", status);
        int devices = push.sendToUsers(targets, new PushMessage(request.title().trim(), request.body().trim(), data));
        log.info("Admin order push sent: adminId={} order={} audiences={} devices={}", adminId, orderNumber,
                request.audiences(), devices);
        return new PushSendResponse(devices);
    }

    private void requireReady() {
        if (!push.isReady()) {
            throw new ApiException(ErrorCode.PUSH_NOT_CONFIGURED);
        }
    }
}

