package com.delivery.payment.repository;

import com.delivery.payment.model.Payment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {

    Optional<Payment> findByProviderOrderId(String providerOrderId);

    /** Grocery order id of a Razorpay order without loading the payment (lock the order first, then load it). */
    @Query("select p.order.id from Payment p where p.providerOrderId = :providerOrderId and p.order is not null")
    Optional<UUID> findOrderIdByProviderOrderId(@Param("providerOrderId") String providerOrderId);

    /** Food order id of a Razorpay order without loading the payment (lock the order first, then load it). */
    @Query("select p.foodOrder.id from Payment p where p.providerOrderId = :providerOrderId and p.foodOrder is not null")
    Optional<UUID> findFoodOrderIdByProviderOrderId(@Param("providerOrderId") String providerOrderId);

    /** Payments of a grocery order, newest first. */
    List<Payment> findByOrderIdOrderByCreatedAtDesc(UUID orderId);

    /** Payments of a food order, newest first. */
    List<Payment> findByFoodOrderIdOrderByCreatedAtDesc(UUID foodOrderId);
}


