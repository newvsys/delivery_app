package com.delivery.dispatch.service;

import com.delivery.fleet.model.AvailabilityStatus;
import com.delivery.fleet.model.DeliveryPerson;
import com.delivery.fleet.repository.DeliveryPersonRepository;
import com.delivery.order.model.FoodOrderStatus;
import com.delivery.order.model.GroceryOrderStatus;
import com.delivery.order.model.OrderType;
import com.delivery.order.repository.FoodOrderRepository;
import com.delivery.order.repository.GroceryOrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Keeps a rider's availability in sync with the orders they carry: BUSY while they have active deliveries (grocery
 * or food), ONLINE otherwise (an OFFLINE rider stays OFFLINE). Also enforces that food and grocery orders are never
 * carried together. Lock order: order first, then the rider.
 */
@Service
@RequiredArgsConstructor
public class RiderAvailabilityService {

    private final DeliveryPersonRepository personRepository;
    private final GroceryOrderRepository groceryOrderRepository;
    private final FoodOrderRepository foodOrderRepository;

    @Transactional(propagation = Propagation.MANDATORY)
    public DeliveryPerson refresh(UUID deliveryPersonId) {
        DeliveryPerson person = personRepository.findByIdForUpdate(deliveryPersonId).orElseThrow();
        groceryOrderRepository.flush();
        long active = activeDeliveries(deliveryPersonId);
        if (person.getAvailabilityStatus() != AvailabilityStatus.OFFLINE) {
            person.setAvailabilityStatus(active > 0 ? AvailabilityStatus.BUSY : AvailabilityStatus.ONLINE);
        }
        return person;
    }

    /** All active deliveries of the rider (grocery + food). */
    @Transactional(propagation = Propagation.MANDATORY)
    public long activeDeliveries(UUID deliveryPersonId) {
        return activeDeliveries(deliveryPersonId, OrderType.GROCERY) + activeDeliveries(deliveryPersonId, OrderType.FOOD);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public long activeDeliveries(UUID deliveryPersonId, OrderType type) {
        return type == OrderType.FOOD
                ? foodOrderRepository.countByDeliveryPersonIdAndStatusIn(deliveryPersonId, FoodOrderStatus.RIDER_ACTIVE)
                : groceryOrderRepository.countByDeliveryPersonIdAndStatusIn(deliveryPersonId,
                        GroceryOrderStatus.RIDER_ACTIVE);
    }

    /** True while the rider carries orders of the other type, i.e. orders of {@code type} must not be added. */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean carriesOtherType(UUID deliveryPersonId, OrderType type) {
        OrderType other = type == OrderType.FOOD ? OrderType.GROCERY : OrderType.FOOD;
        return activeDeliveries(deliveryPersonId, other) > 0;
    }
}


