package com.delivery.order.service;

import com.delivery.common.exception.ApiException;
import com.delivery.common.exception.ErrorCode;
import com.delivery.merchant.model.FoodVendor;
import com.delivery.merchant.repository.FoodVendorRepository;
import com.delivery.notification.OrderNotificationPublisher;
import com.delivery.order.dto.FoodOrderResponse;
import com.delivery.order.dto.FoodOrderSummaryResponse;
import com.delivery.order.model.CancelledBy;
import com.delivery.order.model.FoodOrder;
import com.delivery.order.model.FoodOrderStatus;
import com.delivery.order.repository.FoodOrderRepository;
import com.delivery.user.dto.PageResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/**
 * Order handling by the signed-in food vendor (restaurant): new orders are accepted (preparing), marked ready and
 * handed to the rider. The restaurant only ever sees food orders. It can cancel until pickup (payment refunded).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FoodVendorOrderService {

    private final FoodVendorRepository vendorRepository;
    private final FoodOrderRepository orderRepository;
    private final FoodOrderService orderService;
    private final OrderNotificationPublisher notifications;


    /** Orders of the restaurant (unpaid online orders excluded), newest first; optionally one status. */
    @Transactional(readOnly = true)
    public PageResponse<FoodOrderSummaryResponse> list(UUID userId, FoodOrderStatus status, Pageable pageable) {
        FoodVendor vendor = myVendor(userId);
        Set<FoodOrderStatus> statuses = status == null ? FoodOrderStatus.VENDOR_VISIBLE
                : FoodOrderStatus.VENDOR_VISIBLE.contains(status) ? Set.of(status) : Set.of();
        Pageable page = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by("id")));
        if (statuses.isEmpty()) {
            return PageResponse.from(Page.empty(page));
        }
        return PageResponse.from(orderRepository.findByVendorIdAndStatusIn(vendor.getId(), statuses, page)
                .map(FoodOrderSummaryResponse::from));
    }

    @Transactional(readOnly = true)
    public FoodOrderResponse get(UUID userId, UUID orderId) {
        FoodVendor vendor = myVendor(userId);
        return FoodOrderResponse.forVendor(orderRepository.findByIdAndVendorId(orderId, vendor.getId())
                .filter(o -> o.getStatus() != FoodOrderStatus.PAYMENT_PENDING)
                .orElseThrow(() -> new ApiException(ErrorCode.ORDER_NOT_FOUND)));
    }

    /** PLACED -> ACCEPTED: the kitchen starts preparing; riders can now take the delivery. */
    @Transactional
    public FoodOrderResponse accept(UUID userId, UUID orderId, Integer preparationMinutes) {
        FoodOrder order = lock(userId, orderId);
        requireStatus(order, FoodOrderStatus.PLACED);
        Instant now = Instant.now();
        int minutes = preparationMinutes != null ? preparationMinutes : order.getVendor().getAvgPreparationMinutes();
        order.setStatus(FoodOrderStatus.ACCEPTED);
        order.setAcceptedAt(now);
        order.setEstimatedReadyAt(now.plus(Duration.ofMinutes(minutes)));
        orderRepository.flush();
        notifications.statusChanged(order);
        log.info("Food order accepted by restaurant: orderId={} preparationMinutes={}", orderId, minutes);
        return FoodOrderResponse.forVendor(order);
    }

    /** ACCEPTED -> READY: food packed and ready for pickup by the rider. */
    @Transactional
    public FoodOrderResponse markReady(UUID userId, UUID orderId) {
        FoodOrder order = lock(userId, orderId);
        requireStatus(order, FoodOrderStatus.ACCEPTED);
        order.setStatus(FoodOrderStatus.READY);
        order.setReadyAt(Instant.now());
        orderRepository.flush();
        notifications.statusChanged(order);
        log.info("Food order ready: orderId={}", orderId);
        return FoodOrderResponse.forVendor(order);
    }

    /** Restaurant cancellation until pickup, e.g. a dish ran out. */
    @Transactional
    public FoodOrderResponse cancel(UUID userId, UUID orderId, String reason) {
        FoodOrder order = lock(userId, orderId);
        if (!order.getStatus().isVendorCancellable()) {
            throw new ApiException(ErrorCode.ORDER_NOT_CANCELLABLE);
        }
        orderService.cancel(order, CancelledBy.VENDOR, reason);
        return FoodOrderResponse.forVendor(order);
    }

    private FoodOrder lock(UUID userId, UUID orderId) {
        FoodVendor vendor = myVendor(userId);
        return orderRepository.findByIdAndVendorIdForUpdate(orderId, vendor.getId())
                .filter(o -> o.getStatus() != FoodOrderStatus.PAYMENT_PENDING)
                .orElseThrow(() -> new ApiException(ErrorCode.ORDER_NOT_FOUND));
    }

    private static void requireStatus(FoodOrder order, FoodOrderStatus expected) {
        if (order.getStatus() != expected) {
            throw new ApiException(ErrorCode.ORDER_STATUS_CONFLICT,
                    "The order is " + order.getStatus() + "; this action needs " + expected + ".");
        }
    }

    private FoodVendor myVendor(UUID userId) {
        return vendorRepository.findByUserId(userId)
                .orElseThrow(() -> new ApiException(ErrorCode.FOOD_VENDOR_NOT_FOUND));
    }
}


