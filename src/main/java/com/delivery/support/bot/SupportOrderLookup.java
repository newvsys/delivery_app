package com.delivery.support.bot;

import com.delivery.customer.model.Customer;
import com.delivery.customer.repository.CustomerRepository;
import com.delivery.order.model.FoodOrder;
import com.delivery.order.model.GroceryOrder;
import com.delivery.order.model.OrderType;
import com.delivery.order.repository.FoodOrderRepository;
import com.delivery.order.repository.GroceryOrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Comparator;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Read-only access to the requester's own food / grocery orders for the chatbot and order-linked chats.
 * Always called inside the caller's transaction.
 */
@Component
@RequiredArgsConstructor
public class SupportOrderLookup {

    private static final PageRequest LATEST = PageRequest.of(0, 1, Sort.by(Sort.Direction.DESC, "createdAt"));

    private final CustomerRepository customerRepository;
    private final FoodOrderRepository foodOrderRepository;
    private final GroceryOrderRepository groceryOrderRepository;

    /** The order if it belongs to the user's customer profile; {@code type} null searches both verticals. */
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<OrderSnapshot> find(UUID userId, OrderType type, UUID orderId) {
        if (orderId == null) {
            return Optional.empty();
        }
        return customerRepository.findByUserId(userId).flatMap(customer -> {
            if (type != OrderType.GROCERY) {
                Optional<OrderSnapshot> food = foodOrderRepository.findByIdAndCustomerId(orderId, customer.getId())
                        .map(SupportOrderLookup::snapshot);
                if (food.isPresent() || type == OrderType.FOOD) {
                    return food;
                }
            }
            return groceryOrderRepository.findByIdAndCustomerId(orderId, customer.getId())
                    .map(SupportOrderLookup::snapshot);
        });
    }

    /** The user's most recent food or grocery order. */
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<OrderSnapshot> latest(UUID userId) {
        Optional<Customer> customer = customerRepository.findByUserId(userId);
        if (customer.isEmpty()) {
            return Optional.empty();
        }
        UUID customerId = customer.get().getId();
        Stream<OrderSnapshot> food = foodOrderRepository.findByCustomerId(customerId, LATEST).stream()
                .map(SupportOrderLookup::snapshot);
        Stream<OrderSnapshot> grocery = groceryOrderRepository.findByCustomerId(customerId, LATEST).stream()
                .map(SupportOrderLookup::snapshot);
        return Stream.concat(food, grocery)
                .max(Comparator.comparing(OrderSnapshot::createdAt, Comparator.nullsFirst(Comparator.<Instant>naturalOrder())));
    }

    private static OrderSnapshot snapshot(FoodOrder o) {
        return new OrderSnapshot(OrderType.FOOD, o.getId(), o.getOrderNumber(), o.getStatus().name(),
                o.getStatus().isCustomerCancellable(), o.getStatus().isFinished(), o.getPaymentMethod().name(),
                o.getPaymentStatus().name(), o.getCreatedAt());
    }

    private static OrderSnapshot snapshot(GroceryOrder o) {
        return new OrderSnapshot(OrderType.GROCERY, o.getId(), o.getOrderNumber(), o.getStatus().name(),
                o.getStatus().isCustomerCancellable(), o.getStatus().isFinished(), o.getPaymentMethod().name(),
                o.getPaymentStatus().name(), o.getCreatedAt());
    }
}

