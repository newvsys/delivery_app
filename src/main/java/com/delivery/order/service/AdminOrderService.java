package com.delivery.order.service;

import com.delivery.common.exception.ApiException;
import com.delivery.common.exception.ErrorCode;
import com.delivery.dispatch.service.RiderAvailabilityService;
import com.delivery.notification.OrderNotificationPublisher;
import com.delivery.order.dto.AdminOrderFilter;
import com.delivery.order.dto.AdminOrderStatsResponse;
import com.delivery.order.dto.AdminOrderSummaryResponse;
import com.delivery.order.dto.FoodOrderResponse;
import com.delivery.order.dto.GroceryOrderResponse;
import com.delivery.order.model.CancelledBy;
import com.delivery.order.model.FoodOrder;
import com.delivery.order.model.FoodOrderStatus;
import com.delivery.order.model.GroceryOrder;
import com.delivery.order.model.GroceryOrderStatus;
import com.delivery.order.repository.FoodOrderRepository;
import com.delivery.order.repository.GroceryOrderRepository;
import com.delivery.user.dto.PageResponse;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Platform-admin / support operations on grocery and food orders: search, details, dashboard counts, cancellation
 * (any time before pickup), failed delivery (after pickup), freeing an assigned rider and re-sending the order
 * e-mails. Every write locks the order row (same rules as the store / restaurant / rider flows).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminOrderService {

    private final GroceryOrderRepository groceryRepository;
    private final FoodOrderRepository foodRepository;
    private final GroceryOrderService groceryOrderService;
    private final FoodOrderService foodOrderService;
    private final RiderAvailabilityService riderAvailability;
    private final OrderNotificationPublisher notifications;

    // ---------------------------------------------------------------- dashboard

    @Transactional(readOnly = true)
    public AdminOrderStatsResponse stats() {
        Map<String, Long> grocery = new LinkedHashMap<>();
        for (GroceryOrderStatus s : GroceryOrderStatus.values()) {
            grocery.put(s.name(), 0L);
        }
        groceryRepository.countByStatus().forEach(r -> grocery.put(((Enum<?>) r[0]).name(), (Long) r[1]));
        Map<String, Long> food = new LinkedHashMap<>();
        for (FoodOrderStatus s : FoodOrderStatus.values()) {
            food.put(s.name(), 0L);
        }
        foodRepository.countByStatus().forEach(r -> food.put(((Enum<?>) r[0]).name(), (Long) r[1]));
        return new AdminOrderStatsResponse(grocery, food);
    }

    // ---------------------------------------------------------------- grocery

    @Transactional(readOnly = true)
    public PageResponse<AdminOrderSummaryResponse> listGrocery(GroceryOrderStatus status, AdminOrderFilter filter,
                                                               Pageable pageable) {
        Specification<GroceryOrder> spec = spec("center", status, filter);
        Page<GroceryOrder> orders = groceryRepository.findAll(spec, pageable);
        return PageResponse.from(orders.map(AdminOrderSummaryResponse::fromGrocery));
    }

    @Transactional(readOnly = true)
    public GroceryOrderResponse getGrocery(UUID orderId) {
        return GroceryOrderResponse.forStore(groceryRepository.findById(orderId)
                .orElseThrow(() -> new ApiException(ErrorCode.ORDER_NOT_FOUND)));
    }

    /** Cancels a grocery order before pickup: stock released, online payment voided / refunded, rider freed. */
    @Transactional
    public GroceryOrderResponse cancelGrocery(UUID adminId, UUID orderId, String reason) {
        GroceryOrder order = lockGrocery(orderId);
        if (order.getStatus().isFinished() || order.getStatus() == GroceryOrderStatus.OUT_FOR_DELIVERY) {
            throw new ApiException(ErrorCode.ORDER_NOT_CANCELLABLE, order.getStatus() == GroceryOrderStatus.OUT_FOR_DELIVERY
                    ? "The order was already picked up; report the delivery as failed instead."
                    : "The order is already " + order.getStatus() + ".");
        }
        groceryOrderService.cancel(order, CancelledBy.ADMIN, reason);
        log.info("Grocery order cancelled by admin: orderId={} adminId={}", orderId, adminId);
        return GroceryOrderResponse.forStore(order);
    }

    /** OUT_FOR_DELIVERY -> DELIVERY_FAILED (e.g. rider unreachable); online payment refunded, rider freed. */
    @Transactional
    public GroceryOrderResponse failGroceryDelivery(UUID adminId, UUID orderId, String reason) {
        GroceryOrder order = lockGrocery(orderId);
        if (order.getStatus() != GroceryOrderStatus.OUT_FOR_DELIVERY) {
            throw new ApiException(ErrorCode.ORDER_STATUS_CONFLICT,
                    "The order is " + order.getStatus() + "; only orders out for delivery can fail.");
        }
        groceryOrderService.failDelivery(order, reason);
        if (order.getDeliveryPerson() != null) {
            riderAvailability.refresh(order.getDeliveryPerson().getId());
        }
        log.info("Grocery delivery marked failed by admin: orderId={} adminId={}", orderId, adminId);
        return GroceryOrderResponse.forStore(order);
    }

    /** Takes the order away from its rider before pickup, so another rider can accept it. */
    @Transactional
    public GroceryOrderResponse unassignGroceryRider(UUID adminId, UUID orderId) {
        GroceryOrder order = lockGrocery(orderId);
        if (order.getDeliveryPerson() == null) {
            throw new ApiException(ErrorCode.ORDER_STATUS_CONFLICT, "No delivery partner is assigned to this order.");
        }
        if (!GroceryOrderStatus.DISPATCHABLE.contains(order.getStatus())) {
            throw new ApiException(ErrorCode.ORDER_STATUS_CONFLICT,
                    "The order is " + order.getStatus() + "; only orders not yet picked up can be unassigned.");
        }
        UUID personId = order.getDeliveryPerson().getId();
        order.setDeliveryPerson(null);
        order.setAssignedAt(null);
        order.setRiderPayout(null);
        groceryRepository.flush();
        riderAvailability.refresh(personId);
        log.info("Grocery rider unassigned by admin: orderId={} personId={} adminId={}", orderId, personId, adminId);
        return GroceryOrderResponse.forStore(order);
    }

    /** Sends the e-mail of the current status again (customer + admins). */
    @Transactional
    public void resendGroceryNotification(UUID orderId) {
        GroceryOrder order = groceryRepository.findById(orderId)
                .orElseThrow(() -> new ApiException(ErrorCode.ORDER_NOT_FOUND));
        if (order.getStatus() == GroceryOrderStatus.PAYMENT_PENDING) {
            throw new ApiException(ErrorCode.ORDER_STATUS_CONFLICT, "No e-mail is sent for unpaid online orders.");
        }
        notifications.statusChanged(order);
    }

    // ---------------------------------------------------------------- food

    @Transactional(readOnly = true)
    public PageResponse<AdminOrderSummaryResponse> listFood(FoodOrderStatus status, AdminOrderFilter filter,
                                                            Pageable pageable) {
        Specification<FoodOrder> spec = spec("vendor", status, filter);
        Page<FoodOrder> orders = foodRepository.findAll(spec, pageable);
        return PageResponse.from(orders.map(AdminOrderSummaryResponse::fromFood));
    }

    @Transactional(readOnly = true)
    public FoodOrderResponse getFood(UUID orderId) {
        return FoodOrderResponse.forVendor(foodRepository.findById(orderId)
                .orElseThrow(() -> new ApiException(ErrorCode.ORDER_NOT_FOUND)));
    }

    @Transactional
    public FoodOrderResponse cancelFood(UUID adminId, UUID orderId, String reason) {
        FoodOrder order = lockFood(orderId);
        if (order.getStatus().isFinished() || order.getStatus() == FoodOrderStatus.OUT_FOR_DELIVERY) {
            throw new ApiException(ErrorCode.ORDER_NOT_CANCELLABLE, order.getStatus() == FoodOrderStatus.OUT_FOR_DELIVERY
                    ? "The order was already picked up; report the delivery as failed instead."
                    : "The order is already " + order.getStatus() + ".");
        }
        foodOrderService.cancel(order, CancelledBy.ADMIN, reason);
        log.info("Food order cancelled by admin: orderId={} adminId={}", orderId, adminId);
        return FoodOrderResponse.forVendor(order);
    }

    @Transactional
    public FoodOrderResponse failFoodDelivery(UUID adminId, UUID orderId, String reason) {
        FoodOrder order = lockFood(orderId);
        if (order.getStatus() != FoodOrderStatus.OUT_FOR_DELIVERY) {
            throw new ApiException(ErrorCode.ORDER_STATUS_CONFLICT,
                    "The order is " + order.getStatus() + "; only orders out for delivery can fail.");
        }
        foodOrderService.failDelivery(order, reason);
        if (order.getDeliveryPerson() != null) {
            riderAvailability.refresh(order.getDeliveryPerson().getId());
        }
        log.info("Food delivery marked failed by admin: orderId={} adminId={}", orderId, adminId);
        return FoodOrderResponse.forVendor(order);
    }

    @Transactional
    public FoodOrderResponse unassignFoodRider(UUID adminId, UUID orderId) {
        FoodOrder order = lockFood(orderId);
        if (order.getDeliveryPerson() == null) {
            throw new ApiException(ErrorCode.ORDER_STATUS_CONFLICT, "No delivery partner is assigned to this order.");
        }
        if (!FoodOrderStatus.DISPATCHABLE.contains(order.getStatus())) {
            throw new ApiException(ErrorCode.ORDER_STATUS_CONFLICT,
                    "The order is " + order.getStatus() + "; only orders not yet picked up can be unassigned.");
        }
        UUID personId = order.getDeliveryPerson().getId();
        order.setDeliveryPerson(null);
        order.setAssignedAt(null);
        order.setRiderPayout(null);
        foodRepository.flush();
        riderAvailability.refresh(personId);
        log.info("Food rider unassigned by admin: orderId={} personId={} adminId={}", orderId, personId, adminId);
        return FoodOrderResponse.forVendor(order);
    }

    @Transactional
    public void resendFoodNotification(UUID orderId) {
        FoodOrder order = foodRepository.findById(orderId)
                .orElseThrow(() -> new ApiException(ErrorCode.ORDER_NOT_FOUND));
        if (order.getStatus() == FoodOrderStatus.PAYMENT_PENDING) {
            throw new ApiException(ErrorCode.ORDER_STATUS_CONFLICT, "No e-mail is sent for unpaid online orders.");
        }
        notifications.statusChanged(order);
    }

    // ---------------------------------------------------------------- helpers

    private GroceryOrder lockGrocery(UUID orderId) {
        return groceryRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ApiException(ErrorCode.ORDER_NOT_FOUND));
    }

    private FoodOrder lockFood(UUID orderId) {
        return foodRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ApiException(ErrorCode.ORDER_NOT_FOUND));
    }

    /** Filter shared by grocery and food orders (same attribute names; merchant is "center" / "vendor"). */
    private static <T> Specification<T> spec(String merchantAttribute, Enum<?> status, AdminOrderFilter f) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (f != null) {
                if (f.paymentMethod() != null) {
                    predicates.add(cb.equal(root.get("paymentMethod"), f.paymentMethod()));
                }
                if (f.paymentStatus() != null) {
                    predicates.add(cb.equal(root.get("paymentStatus"), f.paymentStatus()));
                }
                if (f.merchantId() != null) {
                    predicates.add(cb.equal(root.get(merchantAttribute).get("id"), f.merchantId()));
                }
                if (f.deliveryPersonId() != null) {
                    predicates.add(cb.equal(root.get("deliveryPerson").get("id"), f.deliveryPersonId()));
                }
                if (f.orderNumber() != null && !f.orderNumber().isBlank()) {
                    predicates.add(cb.equal(root.get("orderNumber"), f.orderNumber().trim().toUpperCase()));
                }
                if (f.phone() != null && !f.phone().isBlank()) {
                    predicates.add(cb.equal(root.get("deliveryPhone"), f.phone().trim()));
                }
                if (f.from() != null) {
                    predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), f.from()));
                }
                if (f.to() != null) {
                    predicates.add(cb.lessThan(root.get("createdAt"), f.to()));
                }
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
}

