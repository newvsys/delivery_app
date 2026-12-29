package com.delivery.order.service;

import com.delivery.common.exception.ApiException;
import com.delivery.common.exception.ErrorCode;
import com.delivery.merchant.model.FulfilmentCenter;
import com.delivery.merchant.repository.FulfilmentCenterRepository;
import com.delivery.notification.OrderNotificationPublisher;

import com.delivery.order.dto.GroceryOrderResponse;
import com.delivery.order.dto.GroceryOrderSummaryResponse;
import com.delivery.order.model.CancelledBy;
import com.delivery.order.model.GroceryOrder;
import com.delivery.order.model.GroceryOrderStatus;
import com.delivery.order.repository.GroceryOrderRepository;
import com.delivery.user.dto.PageResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/**
 * Order handling by the signed-in fulfilment center (dark store): new orders are accepted, picked and packed, then
 * handed to the rider. The store can cancel until pickup (stock released, payment refunded).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FulfilmentCenterOrderService {

    private final FulfilmentCenterRepository centerRepository;
    private final GroceryOrderRepository orderRepository;
    private final GroceryOrderService orderService;
    private final OrderNotificationPublisher notifications;


    /** Orders of the center (unpaid online orders excluded), newest first; optionally one status. */
    @Transactional(readOnly = true)
    public PageResponse<GroceryOrderSummaryResponse> list(UUID userId, GroceryOrderStatus status, Pageable pageable) {
        FulfilmentCenter center = myCenter(userId);
        Set<GroceryOrderStatus> statuses = status == null ? GroceryOrderStatus.STORE_VISIBLE
                : GroceryOrderStatus.STORE_VISIBLE.contains(status) ? Set.of(status) : Set.of();
        Pageable page = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by("id")));
        if (statuses.isEmpty()) {
            return PageResponse.from(Page.empty(page));
        }
        return PageResponse.from(orderRepository.findByCenterIdAndStatusIn(center.getId(), statuses, page)
                .map(GroceryOrderSummaryResponse::from));
    }

    @Transactional(readOnly = true)
    public GroceryOrderResponse get(UUID userId, UUID orderId) {
        FulfilmentCenter center = myCenter(userId);
        return GroceryOrderResponse.forStore(orderRepository.findByIdAndCenterId(orderId, center.getId())
                .filter(o -> o.getStatus() != GroceryOrderStatus.PAYMENT_PENDING)
                .orElseThrow(() -> new ApiException(ErrorCode.ORDER_NOT_FOUND)));
    }

    /** PLACED -> ACCEPTED: the store starts picking; riders can now take the delivery. */
    @Transactional
    public GroceryOrderResponse accept(UUID userId, UUID orderId) {
        GroceryOrder order = lock(userId, orderId);
        requireStatus(order, GroceryOrderStatus.PLACED);
        order.setStatus(GroceryOrderStatus.ACCEPTED);
        order.setAcceptedAt(Instant.now());
        orderRepository.flush();
        notifications.statusChanged(order);
        log.info("Grocery order accepted by store: orderId={}", orderId);
        return GroceryOrderResponse.forStore(order);
    }

    /** ACCEPTED -> PACKED: ready for pickup by the rider. */
    @Transactional
    public GroceryOrderResponse markPacked(UUID userId, UUID orderId) {
        GroceryOrder order = lock(userId, orderId);
        requireStatus(order, GroceryOrderStatus.ACCEPTED);
        order.setStatus(GroceryOrderStatus.PACKED);
        order.setPackedAt(Instant.now());
        orderRepository.flush();
        notifications.statusChanged(order);
        log.info("Grocery order packed: orderId={}", orderId);
        return GroceryOrderResponse.forStore(order);
    }

    /** Store cancellation until pickup, e.g. items damaged / unavailable. */
    @Transactional
    public GroceryOrderResponse cancel(UUID userId, UUID orderId, String reason) {
        GroceryOrder order = lock(userId, orderId);
        if (!order.getStatus().isStoreCancellable()) {
            throw new ApiException(ErrorCode.ORDER_NOT_CANCELLABLE);
        }
        orderService.cancel(order, CancelledBy.STORE, reason);
        return GroceryOrderResponse.forStore(order);
    }

    private GroceryOrder lock(UUID userId, UUID orderId) {
        FulfilmentCenter center = myCenter(userId);
        return orderRepository.findByIdAndCenterIdForUpdate(orderId, center.getId())
                .filter(o -> o.getStatus() != GroceryOrderStatus.PAYMENT_PENDING)
                .orElseThrow(() -> new ApiException(ErrorCode.ORDER_NOT_FOUND));
    }

    private static void requireStatus(GroceryOrder order, GroceryOrderStatus expected) {
        if (order.getStatus() != expected) {
            throw new ApiException(ErrorCode.ORDER_STATUS_CONFLICT,
                    "The order is " + order.getStatus() + "; this action needs " + expected + ".");
        }
    }

    private FulfilmentCenter myCenter(UUID userId) {
        return centerRepository.findByUserId(userId)
                .orElseThrow(() -> new ApiException(ErrorCode.FULFILMENT_CENTER_NOT_FOUND));
    }
}



