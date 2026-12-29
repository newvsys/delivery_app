package com.delivery.dispatch.service;

import com.delivery.common.exception.ApiException;
import com.delivery.common.exception.ErrorCode;
import com.delivery.common.util.Geo;
import com.delivery.config.GroceryDeliveryProperties;
import com.delivery.dispatch.dto.AvailabilityRequest;
import com.delivery.dispatch.dto.DeliverRequest;
import com.delivery.dispatch.dto.DeliveryRequestResponse;
import com.delivery.dispatch.dto.EarningsResponse;
import com.delivery.dispatch.dto.LocationRequest;
import com.delivery.dispatch.dto.RiderDeliveryResponse;
import com.delivery.dispatch.dto.RiderStatusResponse;
import com.delivery.fleet.model.AvailabilityStatus;
import com.delivery.fleet.model.DeliveryPerson;
import com.delivery.fleet.repository.DeliveryPersonRepository;
import com.delivery.fleet.service.VerificationRules;
import com.delivery.grocery.service.GroceryStorefrontService;
import com.delivery.merchant.model.FulfilmentCenter;
import com.delivery.notification.OrderNotificationPublisher;
import com.delivery.order.model.GroceryOrder;
import com.delivery.order.model.GroceryOrderStatus;
import com.delivery.order.model.OrderPaymentStatus;
import com.delivery.order.model.OrderType;
import com.delivery.order.model.PaymentMethod;
import com.delivery.order.repository.FoodOrderRepository;
import com.delivery.order.repository.GroceryOrderRepository;
import com.delivery.order.service.GroceryOrderService;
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
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Delivery person (rider) operations for grocery orders:
 * <ol>
 *     <li>go ONLINE with a location and keep sending GPS updates;</li>
 *     <li>see nearby delivery requests (orders accepted / packed by the store, not yet taken) and accept one;</li>
 *     <li>pick it up at the store once PACKED (OUT_FOR_DELIVERY), mark arrival at the customer;</li>
 *     <li>deliver against the customer's 4-digit OTP (collecting cash for COD), or report a failed delivery.</li>
 * </ol>
 * A rider is BUSY while carrying orders and becomes ONLINE again afterwards. Grocery orders are never carried
 * together with food orders ({@link RiderFoodDeliveryService}): while a rider has active food deliveries, grocery
 * requests are hidden and accepting one fails with 409 ORDER_TYPE_MISMATCH. Row locks are always taken in the
 * order "grocery order, then rider", so concurrent riders never both get the same order.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RiderDeliveryService {

    private static final Set<GroceryOrderStatus> HISTORY =
            Set.of(GroceryOrderStatus.DELIVERED, GroceryOrderStatus.DELIVERY_FAILED, GroceryOrderStatus.CANCELLED);
    private static final int MAX_REQUESTS = 20;
    private static final int MAX_EARNINGS_DAYS = 92;

    private final DeliveryPersonRepository personRepository;
    private final GroceryOrderRepository orderRepository;
    private final FoodOrderRepository foodOrderRepository;
    private final GroceryOrderService orderService;
    private final RiderAvailabilityService availability;
    private final GroceryDeliveryProperties properties;
    private final OrderNotificationPublisher notifications;


    // ---------------------------------------------------------------- duty status / location

    @Transactional(readOnly = true)
    public RiderStatusResponse status(UUID userId) {
        DeliveryPerson person = me(userId);
        return RiderStatusResponse.from(person, availability.activeDeliveries(person.getId()));
    }

    /** ONLINE needs an approved account and a location; OFFLINE needs no active deliveries. */
    @Transactional
    public RiderStatusResponse setAvailability(UUID userId, AvailabilityRequest request) {
        DeliveryPerson person = lockMe(userId);
        long active = availability.activeDeliveries(person.getId());
        if (request.status() == AvailabilityStatus.ONLINE) {
            VerificationRules.requireActive(person.getVerificationStatus());
            if (request.latitude() != null) {
                person.setCurrentLatitude(request.latitude());
                person.setCurrentLongitude(request.longitude());
                person.setLastLocationAt(Instant.now());
            }
            if (person.getCurrentLatitude() == null) {
                throw new ApiException(ErrorCode.LOCATION_REQUIRED);
            }
            person.setAvailabilityStatus(active > 0 ? AvailabilityStatus.BUSY : AvailabilityStatus.ONLINE);
        } else {
            if (active > 0) {
                throw new ApiException(ErrorCode.HAS_ACTIVE_DELIVERIES);
            }
            person.setAvailabilityStatus(AvailabilityStatus.OFFLINE);
        }
        personRepository.flush();
        log.info("Rider availability: personId={} status={}", person.getId(), person.getAvailabilityStatus());
        return RiderStatusResponse.from(person, active);
    }

    /** GPS ping; shown to customers of the rider's orders for live tracking. */
    @Transactional
    public void updateLocation(UUID userId, LocationRequest request) {
        UUID personId = personRepository.findIdByUserId(userId)
                .orElseThrow(() -> new ApiException(ErrorCode.DELIVERY_PERSON_NOT_FOUND));
        personRepository.updateLocation(personId, request.latitude(), request.longitude(), Instant.now());
    }

    // ---------------------------------------------------------------- delivery requests

    /**
     * Unassigned ACCEPTED / PACKED grocery orders at stores near the rider, closest store first. Empty while the
     * rider carries food orders (food and grocery are never delivered together).
     */
    @Transactional(readOnly = true)
    public List<DeliveryRequestResponse> requests(UUID userId) {
        DeliveryPerson person = me(userId);
        requireOnDuty(person);
        if (availability.carriesOtherType(person.getId(), OrderType.GROCERY)) {
            return List.of();
        }
        double latitude = person.getCurrentLatitude().doubleValue();
        double longitude = person.getCurrentLongitude().doubleValue();
        Geo.BoundingBox box = Geo.BoundingBox.around(latitude, longitude, properties.requestRadiusKm());
        return orderRepository.findDispatchable(GroceryOrderStatus.DISPATCHABLE, box.minLatitude(),
                        box.maxLatitude(), box.minLongitude(), box.maxLongitude(), PageRequest.of(0, 100)).stream()
                .map(o -> new Object[]{o, distanceKm(latitude, longitude, o.getCenter())})
                .filter(pair -> (double) pair[1] <= properties.requestRadiusKm())
                .sorted(Comparator.comparingDouble(pair -> (double) pair[1]))
                .limit(MAX_REQUESTS)
                .map(pair -> {
                    GroceryOrder o = (GroceryOrder) pair[0];
                    return DeliveryRequestResponse.from(o, km((double) pair[1]), payout(o));
                })
                .toList();
    }

    /** Takes the delivery; 409 ORDER_ALREADY_ASSIGNED when another rider was faster. Idempotent for the same rider. */
    @Transactional
    public RiderDeliveryResponse accept(UUID userId, UUID orderId) {
        UUID personId = personRepository.findIdByUserId(userId)
                .orElseThrow(() -> new ApiException(ErrorCode.DELIVERY_PERSON_NOT_FOUND));
        GroceryOrder order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ApiException(ErrorCode.ORDER_NOT_FOUND));
        DeliveryPerson person = personRepository.findByIdForUpdate(personId).orElseThrow();
        if (order.getDeliveryPerson() != null) {
            if (order.getDeliveryPerson().getId().equals(personId)) {
                return RiderDeliveryResponse.from(order);
            }
            throw new ApiException(ErrorCode.ORDER_ALREADY_ASSIGNED);
        }
        requireOnDuty(person);
        if (!GroceryOrderStatus.DISPATCHABLE.contains(order.getStatus())) {
            throw new ApiException(ErrorCode.ORDER_STATUS_CONFLICT,
                    "The order is " + order.getStatus() + " and cannot be taken for delivery.");
        }
        if (availability.carriesOtherType(personId, OrderType.GROCERY)) {
            throw new ApiException(ErrorCode.ORDER_TYPE_MISMATCH);
        }
        if (availability.activeDeliveries(personId, OrderType.GROCERY) >= properties.maxActiveDeliveries()) {
            throw new ApiException(ErrorCode.ACTIVE_DELIVERY_LIMIT_REACHED);
        }
        order.setDeliveryPerson(person);
        order.setAssignedAt(Instant.now());
        order.setRiderPayout(payout(order));
        orderRepository.flush();
        person.setAvailabilityStatus(AvailabilityStatus.BUSY);
        notifications.riderAssigned(order);
        log.info("Delivery accepted: orderId={} personId={}", orderId, personId);
        return RiderDeliveryResponse.from(order);
    }

    /** Gives the delivery back before pickup so another rider can take it. */
    @Transactional
    public void release(UUID userId, UUID orderId, String reason) {
        UUID personId = myId(userId);
        GroceryOrder order = lockAssigned(personId, orderId);
        if (!GroceryOrderStatus.DISPATCHABLE.contains(order.getStatus())) {
            throw new ApiException(ErrorCode.ORDER_STATUS_CONFLICT, "Only deliveries not yet picked up can be released.");
        }
        order.setDeliveryPerson(null);
        order.setAssignedAt(null);
        order.setRiderPayout(null);
        availability.refresh(personId);
        log.info("Delivery released: orderId={} personId={} reason={}", orderId, personId, reason);
    }

    // ---------------------------------------------------------------- pickup / delivery

    /** PACKED -> OUT_FOR_DELIVERY once the rider has the bag. */
    @Transactional
    public RiderDeliveryResponse pickUp(UUID userId, UUID orderId) {
        GroceryOrder order = lockAssigned(myId(userId), orderId);
        if (order.getStatus() != GroceryOrderStatus.PACKED) {
            throw new ApiException(ErrorCode.ORDER_STATUS_CONFLICT, order.getStatus() == GroceryOrderStatus.ACCEPTED
                    ? "The store is still packing this order." : "The order is " + order.getStatus() + ".");
        }
        order.setStatus(GroceryOrderStatus.OUT_FOR_DELIVERY);
        order.setPickedUpAt(Instant.now());
        orderRepository.flush();
        notifications.statusChanged(order);
        log.info("Order picked up: orderId={}", orderId);
        return RiderDeliveryResponse.from(order);
    }

    /** Rider reached the customer's address (lets the app notify the customer). */
    @Transactional
    public RiderDeliveryResponse arrived(UUID userId, UUID orderId) {
        GroceryOrder order = lockAssigned(myId(userId), orderId);
        requireOutForDelivery(order);
        if (order.getArrivedAt() == null) {
            order.setArrivedAt(Instant.now());
            orderRepository.flush();
            notifications.riderArrived(order);
        }
        return RiderDeliveryResponse.from(order);
    }

    /**
     * Completes the delivery with the customer's OTP. Wrong codes are counted (the count survives the error
     * response); after too many the rider must contact support or report a failed delivery.
     */
    @Transactional(noRollbackFor = ApiException.class)
    public RiderDeliveryResponse deliver(UUID userId, UUID orderId, DeliverRequest request) {
        UUID personId = myId(userId);
        GroceryOrder order = lockAssigned(personId, orderId);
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
        order.setStatus(GroceryOrderStatus.DELIVERED);
        order.setDeliveredAt(now);
        if (order.getArrivedAt() == null) {
            order.setArrivedAt(now);
        }
        DeliveryPerson person = availability.refresh(personId);
        person.setTotalDeliveries(person.getTotalDeliveries() + 1);
        personRepository.flush();
        notifications.statusChanged(order);
        log.info("Order delivered: orderId={} personId={}", orderId, personId);
        return RiderDeliveryResponse.from(order);
    }

    /** Picked-up order could not be delivered (customer unreachable / refused); online payments are refunded. */
    @Transactional
    public RiderDeliveryResponse fail(UUID userId, UUID orderId, String reason) {
        UUID personId = myId(userId);
        GroceryOrder order = lockAssigned(personId, orderId);
        requireOutForDelivery(order);
        orderService.failDelivery(order, reason);
        availability.refresh(personId);
        return RiderDeliveryResponse.from(order);
    }

    // ---------------------------------------------------------------- history / earnings

    /** Active deliveries (assigned, not finished) or history (delivered / failed / cancelled), newest first. */
    @Transactional(readOnly = true)
    public PageResponse<RiderDeliveryResponse> deliveries(UUID userId, boolean active, Pageable pageable) {
        UUID personId = myId(userId);
        Pageable page = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                Sort.by(Sort.Direction.DESC, "assignedAt").and(Sort.by("id")));
        return PageResponse.from(orderRepository.findByDeliveryPersonIdAndStatusIn(personId,
                active ? GroceryOrderStatus.RIDER_ACTIVE : HISTORY, page).map(RiderDeliveryResponse::from));
    }

    @Transactional(readOnly = true)
    public RiderDeliveryResponse delivery(UUID userId, UUID orderId) {
        return RiderDeliveryResponse.from(orderRepository.findByIdAndDeliveryPersonId(orderId, myId(userId))
                .orElseThrow(() -> new ApiException(ErrorCode.ORDER_NOT_FOUND)));
    }

    /** Delivered orders, fees and COD cash between two dates (inclusive, IST); defaults to today. */
    @Transactional(readOnly = true)
    public EarningsResponse earnings(UUID userId, LocalDate from, LocalDate to) {
        UUID personId = myId(userId);
        LocalDate today = LocalDate.now(GroceryStorefrontService.ZONE);
        LocalDate start = from == null ? today : from;
        LocalDate end = to == null ? (from == null ? today : start) : to;
        if (end.isBefore(start) || ChronoUnit.DAYS.between(start, end) >= MAX_EARNINGS_DAYS) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "to must not be before from, and the range must be at most " + MAX_EARNINGS_DAYS + " days.");
        }
        Instant fromInstant = start.atStartOfDay(GroceryStorefrontService.ZONE).toInstant();
        Instant toInstant = end.plusDays(1).atStartOfDay(GroceryStorefrontService.ZONE).toInstant();
        List<Object[]> rows = orderRepository.earnings(personId, fromInstant, toInstant);
        Object[] grocery = rows.isEmpty() ? new Object[3] : rows.get(0);
        List<Object[]> foodRows = foodOrderRepository.earnings(personId, fromInstant, toInstant);
        Object[] food = foodRows.isEmpty() ? new Object[3] : foodRows.get(0);
        return new EarningsResponse(fromInstant, toInstant, count(grocery[0]) + count(food[0]),
                money(grocery[1]).add(money(food[1])), money(grocery[2]).add(money(food[2])));
    }

    private static long count(Object value) {
        return value == null ? 0 : ((Number) value).longValue();
    }

    // ---------------------------------------------------------------- helpers

    /** Rider's fee: base + per started km from store to customer. */
    private BigDecimal payout(GroceryOrder order) {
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

    private static void requireOutForDelivery(GroceryOrder order) {
        if (order.getStatus() != GroceryOrderStatus.OUT_FOR_DELIVERY) {
            throw new ApiException(ErrorCode.ORDER_STATUS_CONFLICT,
                    "The order is " + order.getStatus() + "; pick it up first.");
        }
    }

    private static boolean otpMatches(String expected, String given) {
        return expected != null && given != null && MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8), given.trim().getBytes(StandardCharsets.UTF_8));
    }

    /** 404 for orders not assigned to this rider. */
    private GroceryOrder lockAssigned(UUID personId, UUID orderId) {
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

    private DeliveryPerson lockMe(UUID userId) {
        return personRepository.findByIdForUpdate(myId(userId)).orElseThrow();
    }

    private static double distanceKm(double latitude, double longitude, FulfilmentCenter center) {
        return Geo.distanceKm(latitude, longitude, center.getLatitude().doubleValue(),
                center.getLongitude().doubleValue());
    }

    private static BigDecimal km(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal money(Object value) {
        return value == null ? BigDecimal.ZERO.setScale(2)
                : new BigDecimal(value.toString()).setScale(2, RoundingMode.HALF_UP);
    }
}

