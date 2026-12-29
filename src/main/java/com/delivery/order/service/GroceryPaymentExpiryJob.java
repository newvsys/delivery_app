package com.delivery.order.service;

import com.delivery.order.repository.GroceryOrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Cancels online grocery orders whose payment window passed and releases their reserved stock. */
@Slf4j
@Component
@RequiredArgsConstructor
public class GroceryPaymentExpiryJob {

    private static final int BATCH_SIZE = 100;

    private final GroceryOrderRepository orderRepository;
    private final GroceryOrderPaymentService paymentService;

    @Scheduled(cron = "${app.grocery.checkout.expiry-cron}", zone = "Asia/Kolkata")
    public void expireUnpaidOrders() {
        List<UUID> ids = orderRepository.findPaymentExpiredIds(Instant.now(), PageRequest.of(0, BATCH_SIZE));
        for (UUID id : ids) {
            try {
                paymentService.expireIfOverdue(id);
            } catch (RuntimeException e) {
                // e.g. Razorpay unreachable: retried on the next run
                log.warn("Could not expire unpaid grocery order {}: {}", id, e.getMessage());
            }
        }
        if (!ids.isEmpty()) {
            log.info("Unpaid grocery orders processed: {}", ids.size());
        }
    }
}

