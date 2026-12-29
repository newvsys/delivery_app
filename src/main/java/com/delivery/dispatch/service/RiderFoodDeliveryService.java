package com.delivery.dispatch.service;

import com.delivery.common.exception.ApiException;
import com.delivery.common.exception.ErrorCode;
import com.delivery.common.util.Geo;
import com.delivery.config.FoodDeliveryProperties;
import com.delivery.dispatch.dto.DeliverRequest;
import com.delivery.dispatch.dto.FoodDeliveryRequestResponse;
import com.delivery.dispatch.dto.RiderFoodDeliveryResponse;
import com.delivery.fleet.model.AvailabilityStatus;
import com.delivery.fleet.model.DeliveryPerson;
import com.delivery.fleet.repository.DeliveryPersonRepository;
import com.delivery.fleet.service.VerificationRules;
import com.delivery.merchant.model.FoodVendor;
import com.delivery.notification.OrderNotificationPublisher;
import com.delivery.order.model.FoodOrder;
import com.delivery.order.model.FoodOrderStatus;
import com.delivery.order.model.OrderPaymentStatus;
import com.delivery.order.model.OrderType;
import com.delivery.order.model.PaymentMethod;
import com.delivery.order.repository.FoodOrderRepository;
import com.delivery.order.service.FoodOrderService;
import com.delivery.user.dto.PageResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Rider operations for food orders. A food order is always picked up at the restaurant and delivered as its own
 * order: a rider carrying grocery orders cannot take food orders (and vice versa, see {@link RiderDeliveryService}),
 * and at most {@code app.food.delivery.max-active-deliveries} food orders are carried at once (default 1).
 * Row locks are always taken in the order "food order, then rider".
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RiderFoodDeliveryService {

    private static final Set<FoodOrderStatus> HISTORY =
            Set.of(FoodOrderStatus.DELIVERED, FoodOrderStatus.DELIVERY_FAILED, FoodOrderStatus.CANCELLED);
    private static final int MAX_REQUESTS = 20;

    private final DeliveryPersonRepository personRepository;
    private final FoodOrderRepository orderRepository;
    private final FoodOrderService orderService;
    private final RiderAvailabilityService availability;
    private final FoodDeliveryProperties properties;
    private final OrderNotificationPublisher notifications;


    // ---------------------------------------------------------------- delivery requests

    /**
     * Unassigned ACCEPTED / READY food orders at restaurants near the rider, closest first. Empty while the rider
     * carries grocery orders.
     */
    @Transactional(readOnly = true)
    public List<FoodDeliveryRequestResponse> requests(UUID userId) {
        DeliveryPerson person = me(userId);
        requireOnDuty(person);
        if (availability.carriesOtherType(person.getId(), OrderType.FOOD)) {
            return List.of();
        }
        double latitude = person.getCurrentLatitude().doubleValue();
        double longitude = person.getCurrentLongitude().doubleValue();
        Geo.BoundingBox box = Geo.BoundingBox.around(latitude, longitude, properties.requestRadiusKm());
        return orderRepository.findDispatchable(FoodOrderStatus.DISPATCHABLE, box.minLatitude(), box.maxLatitude(),
                        box.minLongitude(), box.maxLongitude(), PageRequest.of(0, 100)).stream()
                .map(o -> new Located(o, distanceKm(latitude, longitude, o.getVendor())))
                .filter(l -> l.distanceKm() <= properties.requestRadiusKm())
                .sorted(Comparator.comparingDouble(Located::distanceKm))
                .limit(MAX_REQUESTS)
                .map(l -> FoodDeliveryRequestResponse.from(l.order(), km(l.distanceKm()), payout(l.order())))
                .toList();
    }

    /**
     * Takes the food delivery; 409 ORDER_ALREADY_ASSIGNED when another rider was faster, 409 ORDER_TYPE_MISMATCH
     * while carrying grocery orders. Idempotent for the same rider.
     */
    @Transactional
    public RiderFoodDeliveryResponse accept(UUID userId, UUID orderId) {
        UUID personId = myId(userId);
        FoodOrder order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ApiException(ErrorCode.ORDER_NOT_FOUND));
        DeliveryPerson person = personRepository.findByIdForUpdate(personId).orElseThrow();
        if (order.getDeliveryPerson() != null) {
            if (order.getDeliveryPerson().getId().equals(personId)) {
                return RiderFoodDeliveryResponse.from(order);
            }
            throw new ApiException(ErrorCode.ORDER_ALREADY_ASSIGNED);
        }
        requireOnDuty(person);
        if (!FoodOrderStatus.DISPATCHABLE.contains(order.getStatus())) {
            throw new ApiException(ErrorCode.ORDER_STATUS_CONFLICT,
                    "The order is " + order.getStatus() + " and cannot be taken for delivery.");
        }
        if (availability.carriesOtherType(personId, OrderType.FOOD)) {
            throw new ApiException(ErrorCode.ORDER_TYPE_MISMATCH);
        }
        if (availability.activeDeliveries(personId, OrderType.FOOD) >= properties.maxActiveDeliveries()) {
            throw new ApiException(ErrorCode.ACTIVE_DELIVERY_LIMIT_REACHED);
        }
        order.setDeliveryPerson(person);
        order.setAssignedAt(Instant.now());
        order.setRiderPayout(payout(order));
        orderRepository.flush();
        person.setAvailabilityStatus(AvailabilityStatus.BUSY);
        notifications.riderAssigned(order);
        log.info("Food delivery accepted: orderId={} personId={}", orderId, personId);
        return RiderFoodDeliveryResponse.from(order);
    }

    /** Gives the delivery back before pickup so another rider can take it. */
    @Transactional
    public void release(UUID userId, UUID orderId, String reason) {
        UUID personId = myId(userId);
        FoodOrder order = lockAssigned(personId, orderId);
        if (!FoodOrderStatus.DISPATCHABLE.contains(order.getStatus())) {
            throw new ApiException(ErrorCode.ORDER_STATUS_CONFLICT, "Only deliveries not yet picked up can be released.");
        }
        order.setDeliveryPerson(null);
        order.setAssignedAt(null);
        order.setRiderPayout(null);
        availability.refresh(personId);
        log.info("Food delivery released: orderId={} personId={} reason={}", orderId, personId, reason);
    }

    // ---------------------------------------------------------------- pickup / delivery

    /** READY -> OUT_FOR_DELIVERY once the rider has the food. */
    @Transactional
    public RiderFoodDeliveryResponse pickUp(UUID userId, UUID orderId) {
        FoodOrder order = lockAssigned(myId(userId), orderId);
        if (order.getStatus() != FoodOrderStatus.READY) {
            throw new ApiException(ErrorCode.ORDER_STATUS_CONFLICT, order.getStatus() == FoodOrderStatus.ACCEPTED
                    ? "The restaurant is still preparing this order." : "The order is " + order.getStatus() + ".");
        }
        order.setStatus(FoodOrderStatus.OUT_FOR_DELIVERY);
        order.setPickedUpAt(Instant.now());
        orderRepository.flush();
        notifications.statusChanged(order);
        log.info("Food order picked up: orderId={}", orderId);
        return RiderFoodDeliveryResponse.from(order);
    }

    @Transactional
    public RiderFoodDeliveryResponse arrived(UUID userId, UUID orderId) {
        FoodOrder order = lockAssigned(myId(userId), orderId);
        requireOutForDelivery(order);
        if (order.getArrivedAt() == null) {
            order.setArrivedAt(Instant.now());
            orderRepository.flush();
            notifications.riderArrived(order);
        }
        return RiderFoodDeliveryResponse.from(order);
    }

    /** Completes the delivery with the customer's OTP (wrong codes are counted and survive the error response). */
    @Transactional(noRollbackFor = ApiException.class)
    public RiderFoodDeliveryResponse deliver(UUID userId, UUID orderId, DeliverRequest request) {
        UUID personId = myId(userId);
        FoodOrder order = lockAssigned(personId, orderId);
        requireOutForDelivery(order);
        if (order.getDeliveryOtpAttempts() >= properties.maxOtpAttempts()) {
            throw new ApiException(ErrorCode.OTP_LIMIT_EXCEEDED,
                    "Too many wrong delivery codes. Contact support or report the delivery as failed.");
        }
        if (!otpMatches(order.getDeliveryOtp(), request.otp())) {
            order.setDeliveryOtpAttempts(order.getDeliveryOtpAttempts() + 1);
            orderRepository.flush();
            throw new ApiException(ErrorCode.INVALID_DELIVERY_OTP);
        }
        Instant now = Instant.now();
        if (order.getPaymentMethod() == PaymentMethod.CASH_ON_DELIVERY) {
            if (!Boolean.TRUE.equals(request.cashCollected())) {
                throw new ApiException(ErrorCode.VALIDATION_FAILED,
                        "Collect " + order.getTotalAmount() + " in cash and send cashCollected=true.");
            }
            order.setPaymentStatus(OrderPaymentStatus.PAID);
            order.setPaidAt(now);
        }
        order.setStatus(FoodOrderStatus.DELIVERED);
        order.setDeliveredAt(now);
        if (order.getArrivedAt() == null) {
            order.setArrivedAt(now);
        }
        orderRepository.flush();
        DeliveryPerson person = availability.refresh(personId);
        person.setTotalDeliveries(person.getTotalDeliveries() + 1);
        personRepository.flush();
        notifications.statusChanged(order);
        log.info("Food order delivered: orderId={} personId={}", orderId, personId);
        return RiderFoodDeliveryResponse.from(order);
    }

    /** Picked-up order could not be delivered; online payments are refunded. */
    @Transactional
    public RiderFoodDeliveryResponse fail(UUID userId, UUID orderId, String reason) {
        UUID personId = myId(userId);
        FoodOrder order = lockAssigned(personId, orderId);
        requireOutForDelivery(order);
        orderService.failDelivery(order, reason);
        availability.refresh(personId);
        return RiderFoodDeliveryResponse.from(order);
    }

    // ---------------------------------------------------------------- history

    /** Active food deliveries or history (delivered / failed / cancelled), newest first. */
    @Transactional(readOnly = true)
    public PageResponse<RiderFoodDeliveryResponse> deliveries(UUID userId, boolean active, Pageable pageable) {
        UUID personId = myId(userId);
        Pageable page = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                Sort.by(Sort.Direction.DESC, "assignedAt").and(Sort.by("id")));
        return PageResponse.from(orderRepository.findByDeliveryPersonIdAndStatusIn(personId,
                active ? FoodOrderStatus.RIDER_ACTIVE : HISTORY, page).map(RiderFoodDeliveryResponse::from));
    }

    @Transactional(readOnly = true)
    public RiderFoodDeliveryResponse delivery(UUID userId, UUID orderId) {
        return RiderFoodDeliveryResponse.from(orderRepository.findByIdAndDeliveryPersonId(orderId, myId(userId))
                .orElseThrow(() -> new ApiException(ErrorCode.ORDER_NOT_FOUND)));
    }

    // ---------------------------------------------------------------- helpers

    private record Located(FoodOrder order, double distanceKm) {
    }

    /** Rider's fee: base + per started km from restaurant to customer. */
    private BigDecimal payout(FoodOrder order) {
        BigDecimal km = order.getDeliveryDistanceKm() == null ? BigDecimal.ZERO
                : order.getDeliveryDistanceKm().setScale(0, RoundingMode.CEILING);
        return properties.riderBaseFee().add(properties.riderFeePerKm().multiply(km)).setScale(2, RoundingMode.HALF_UP);
    }

    private static void requireOnDuty(DeliveryPerson person) {
        VerificationRules.requireActive(person.getVerificationStatus());
        if (person.getAvailabilityStatus() == AvailabilityStatus.OFFLINE) {
            throw new ApiException(ErrorCode.RIDER_OFFLINE);
        }
        if (person.getCurrentLatitude() == null || person.getCurrentLongitude() == null) {
            throw new ApiException(ErrorCode.LOCATION_REQUIRED);
        }
    }

    private static void requireOutForDelivery(FoodOrder order) {
        if (order.getStatus() != FoodOrderStatus.OUT_FOR_DELIVERY) {
            throw new ApiException(ErrorCode.ORDER_STATUS_CONFLICT,
                    "The order is " + order.getStatus() + "; pick it up first.");
        }
    }

    private static boolean otpMatches(String expected, String given) {
        return expected != null && given != null && MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8), given.trim().getBytes(StandardCharsets.UTF_8));
    }

    private FoodOrder lockAssigned(UUID personId, UUID orderId) {
        return orderRepository.findByIdAndDeliveryPersonIdForUpdate(orderId, personId)
                .orElseThrow(() -> new ApiException(ErrorCode.ORDER_NOT_FOUND));
    }

    private DeliveryPerson me(UUID userId) {
        return personRepository.findByUserId(userId)
                .orElseThrow(() -> new ApiException(ErrorCode.DELIVERY_PERSON_NOT_FOUND));
    }

    private UUID myId(UUID userId) {
        return personRepository.findIdByUserId(userId)
                .orElseThrow(() -> new ApiException(ErrorCode.DELIVERY_PERSON_NOT_FOUND));
    }

    private static double distanceKm(double latitude, double longitude, FoodVendor vendor) {
        return Geo.distanceKm(latitude, longitude, vendor.getLatitude().doubleValue(),
                vendor.getLongitude().doubleValue());
    }

    private static BigDecimal km(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP);
    }
}


