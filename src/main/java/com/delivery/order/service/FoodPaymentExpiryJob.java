package com.delivery.order.service;

import com.delivery.order.repository.FoodOrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Cancels online food orders whose payment window passed. */
@Slf4j
@Component
@RequiredArgsConstructor
public class FoodPaymentExpiryJob {

    private static final int BATCH_SIZE = 100;

    private final FoodOrderRepository orderRepository;
    private final FoodOrderPaymentService paymentService;

    @Scheduled(cron = "${app.food.checkout.expiry-cron}", zone = "Asia/Kolkata")
    public void expireUnpaidOrders() {
        List<UUID> ids = orderRepository.findPaymentExpiredIds(Instant.now(), PageRequest.of(0, BATCH_SIZE));
        for (UUID id : ids) {
            try {
                paymentService.expireIfOverdue(id);
            } catch (RuntimeException e) {
                // e.g. Razorpay unreachable: retried on the next run
                log.warn("Could not expire unpaid food order {}: {}", id, e.getMessage());
            }
        }
        if (!ids.isEmpty()) {
            log.info("Unpaid food orders processed: {}", ids.size());
        }
    }
}


