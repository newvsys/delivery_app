package com.delivery.order.service;

import com.delivery.common.exception.ApiException;
import com.delivery.common.exception.ErrorCode;
import com.delivery.common.util.Geo;
import com.delivery.customer.model.Customer;
import com.delivery.customer.service.CustomerService;
import com.delivery.fleet.model.DeliveryPerson;
import com.delivery.merchant.model.MerchantBusiness;
import com.delivery.order.dto.OrderTrackingResponse;
import com.delivery.order.dto.OrderTrackingResponse.Phase;
import com.delivery.order.dto.OrderTrackingResponse.Point;
import com.delivery.order.dto.OrderTrackingResponse.Rider;
import com.delivery.order.model.FoodOrder;
import com.delivery.order.model.FoodOrderStatus;
import com.delivery.order.model.GroceryOrder;
import com.delivery.order.model.GroceryOrderStatus;
import com.delivery.order.model.OrderType;
import com.delivery.order.repository.FoodOrderRepository;
import com.delivery.order.repository.GroceryOrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Customer-side live tracking of grocery / food orders. The rider's GPS position comes from the rider app
 * ({@code PUT /v1/delivery-persons/me/location}); it is shared only while the rider handles this order.
 */
@Service
@RequiredArgsConstructor
public class OrderTrackingService {

    /** Average city riding speed used for the rough ETA. */
    private static final double AVG_SPEED_KMPH = 20.0;
    /** Straight line -> road distance. */
    private static final double ROAD_FACTOR = 1.3;
    private static final Duration STALE_AFTER = Duration.ofMinutes(2);
    private static final int POLL_LIVE_SECONDS = 10;
    private static final int POLL_WAITING_SECONDS = 30;

    private final CustomerService customerService;
    private final GroceryOrderRepository groceryRepository;
    private final FoodOrderRepository foodRepository;

    @Transactional(readOnly = true)
    public OrderTrackingResponse grocery(UUID userId, UUID orderId) {
        Customer customer = customerService.getMyCustomer(userId);
        GroceryOrder o = groceryRepository.findByIdAndCustomerId(orderId, customer.getId())
                .orElseThrow(() -> new ApiException(ErrorCode.ORDER_NOT_FOUND));
        GroceryOrderStatus s = o.getStatus();
        boolean closed = s == GroceryOrderStatus.CANCELLED || s == GroceryOrderStatus.DELIVERY_FAILED
                || s == GroceryOrderStatus.PAYMENT_PENDING;
        return build(OrderType.GROCERY, o.getId(), o.getOrderNumber(), s.name(), closed,
                s == GroceryOrderStatus.DELIVERED, s == GroceryOrderStatus.OUT_FOR_DELIVERY,
                o.getDeliveryPerson(), o.getCenter(), o.getCenter().getCenterName(),
                destination(o.getAddressLine1(), o.getAddressLine2(), o.getLandmark(), o.getCity(), o.getLatitude(),
                        o.getLongitude()),
                o.getAssignedAt(), o.getPickedUpAt(), o.getArrivedAt(), o.getDeliveredAt(), 0);
    }

    @Transactional(readOnly = true)
    public OrderTrackingResponse food(UUID userId, UUID orderId) {
        Customer customer = customerService.getMyCustomer(userId);
        FoodOrder o = foodRepository.findByIdAndCustomerId(orderId, customer.getId())
                .orElseThrow(() -> new ApiException(ErrorCode.ORDER_NOT_FOUND));
        FoodOrderStatus s = o.getStatus();
        boolean closed = s == FoodOrderStatus.CANCELLED || s == FoodOrderStatus.DELIVERY_FAILED
                || s == FoodOrderStatus.PAYMENT_PENDING;
        int prepMinutesLeft = o.getEstimatedReadyAt() == null || o.getReadyAt() != null ? 0
                : (int) Math.max(0, Duration.between(Instant.now(), o.getEstimatedReadyAt()).toMinutes());
        return build(OrderType.FOOD, o.getId(), o.getOrderNumber(), s.name(), closed,
                s == FoodOrderStatus.DELIVERED, s == FoodOrderStatus.OUT_FOR_DELIVERY,
                o.getDeliveryPerson(), o.getVendor(), o.getVendor().getOutletName(),
                destination(o.getAddressLine1(), o.getAddressLine2(), o.getLandmark(), o.getCity(), o.getLatitude(),
                        o.getLongitude()),
                o.getAssignedAt(), o.getPickedUpAt(), o.getArrivedAt(), o.getDeliveredAt(), prepMinutesLeft);
    }

    // ---------------------------------------------------------------- shared

    private static OrderTrackingResponse build(OrderType type, UUID id, String number, String status, boolean closed,
                                               boolean delivered, boolean outForDelivery, DeliveryPerson person,
                                               MerchantBusiness merchant, String merchantName, Point destination,
                                               Instant assignedAt, Instant pickedUpAt, Instant arrivedAt,
                                               Instant deliveredAt, int prepMinutesLeft) {
        Phase phase;
        if (delivered) {
            phase = Phase.DELIVERED;
        } else if (closed) {
            phase = Phase.CLOSED;
        } else if (person == null) {
            phase = Phase.WAITING_FOR_RIDER;
        } else if (outForDelivery) {
            phase = arrivedAt != null ? Phase.ARRIVED : Phase.RIDER_TO_CUSTOMER;
        } else {
            phase = Phase.RIDER_TO_PICKUP;
        }
        boolean live = person != null && (phase == Phase.RIDER_TO_PICKUP || phase == Phase.RIDER_TO_CUSTOMER
                || phase == Phase.ARRIVED);

        Point pickup = new Point(merchantName, null, merchant.getLatitude(), merchant.getLongitude(), null, null);
        Point riderLocation = null;
        if (live && person.getCurrentLatitude() != null && person.getCurrentLongitude() != null) {
            boolean stale = person.getLastLocationAt() == null
                    || person.getLastLocationAt().isBefore(Instant.now().minus(STALE_AFTER));
            riderLocation = new Point(null, null, person.getCurrentLatitude(), person.getCurrentLongitude(),
                    person.getLastLocationAt(), stale);
        }

        Double storeToCustomer = km(pickup, destination);
        Double riderToPickup = phase == Phase.RIDER_TO_PICKUP ? km(riderLocation, pickup) : null;
        Double riderToCustomer = phase == Phase.RIDER_TO_CUSTOMER || phase == Phase.ARRIVED
                ? km(riderLocation, destination) : null;

        Integer eta = switch (phase) {
            case WAITING_FOR_RIDER -> storeToCustomer == null ? null : prepMinutesLeft + minutes(storeToCustomer) + 5;
            case RIDER_TO_PICKUP -> storeToCustomer == null ? null
                    : Math.max(prepMinutesLeft, riderToPickup == null ? 5 : minutes(riderToPickup))
                    + minutes(storeToCustomer);
            case RIDER_TO_CUSTOMER -> riderToCustomer != null ? Integer.valueOf(Math.max(1, minutes(riderToCustomer)))
                    : storeToCustomer == null ? null : Integer.valueOf(minutes(storeToCustomer));
            case ARRIVED -> 0;
            default -> null;
        };
        Integer poll = switch (phase) {
            case RIDER_TO_PICKUP, RIDER_TO_CUSTOMER, ARRIVED -> POLL_LIVE_SECONDS;
            case WAITING_FOR_RIDER -> POLL_WAITING_SECONDS;
            default -> null;
        };
        Rider rider = person == null || phase == Phase.CLOSED ? null : new Rider(person.getId(),
                person.getUser().getFullName(), live ? person.getUser().getPhone() : null, person.getProfilePhotoUrl());

        return new OrderTrackingResponse(id, number, type, status, phase, live, rider, riderLocation, pickup,
                destination, round(riderToPickup),
                round(riderToCustomer != null ? riderToCustomer : phase == Phase.DELIVERED ? null : storeToCustomer),
                eta, assignedAt, pickedUpAt, arrivedAt, deliveredAt, poll);
    }

    private static Point destination(String line1, String line2, String landmark, String city, BigDecimal lat,
                                     BigDecimal lon) {
        String address = Stream.of(line2, line1, landmark, city).filter(Objects::nonNull).map(String::trim)
                .filter(s -> !s.isEmpty()).collect(Collectors.joining(", "));
        return new Point(null, address, lat, lon, null, null);
    }

    private static Double km(Point a, Point b) {
        if (a == null || b == null || a.latitude() == null || a.longitude() == null || b.latitude() == null
                || b.longitude() == null) {
            return null;
        }
        return Geo.distanceKm(a.latitude().doubleValue(), a.longitude().doubleValue(), b.latitude().doubleValue(),
                b.longitude().doubleValue());
    }

    private static int minutes(double straightLineKm) {
        return (int) Math.ceil(straightLineKm * ROAD_FACTOR / AVG_SPEED_KMPH * 60);
    }

    private static BigDecimal round(Double km) {
        return km == null ? null : BigDecimal.valueOf(km).setScale(2, RoundingMode.HALF_UP);
    }
}


