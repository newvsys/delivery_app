package com.delivery.order.repository;

import com.delivery.order.model.FoodOrder;
import com.delivery.order.model.FoodOrderStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FoodOrderRepository extends JpaRepository<FoodOrder, UUID>, JpaSpecificationExecutor<FoodOrder> {

    Optional<FoodOrder> findByIdAndCustomerId(UUID id, UUID customerId);

    @EntityGraph(attributePaths = "vendor")
    Page<FoodOrder> findByCustomerId(UUID customerId, Pageable pageable);

    @EntityGraph(attributePaths = "vendor")
    Page<FoodOrder> findByCustomerIdAndStatus(UUID customerId, FoodOrderStatus status, Pageable pageable);

    /** Row lock; serializes payment callbacks, webhooks, cancellation and expiry of one order. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from FoodOrder o where o.id = :id")
    Optional<FoodOrder> findByIdForUpdate(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from FoodOrder o where o.id = :id and o.customer.id = :customerId")
    Optional<FoodOrder> findByIdAndCustomerIdForUpdate(@Param("id") UUID id, @Param("customerId") UUID customerId);

    /** Ids of unpaid online orders whose payment window has passed (oldest first). */
    @Query("""
            select o.id from FoodOrder o
            where o.status = com.delivery.order.model.FoodOrderStatus.PAYMENT_PENDING and o.paymentExpiresAt < :now
            order by o.paymentExpiresAt
            """)
    List<UUID> findPaymentExpiredIds(@Param("now") Instant now, Pageable pageable);

    // ---------------------------------------------------------------- food vendor

    Optional<FoodOrder> findByIdAndVendorId(UUID id, UUID vendorId);

    Page<FoodOrder> findByVendorIdAndStatusIn(UUID vendorId, Collection<FoodOrderStatus> statuses, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from FoodOrder o where o.id = :id and o.vendor.id = :vendorId")
    Optional<FoodOrder> findByIdAndVendorIdForUpdate(@Param("id") UUID id, @Param("vendorId") UUID vendorId);

    // ---------------------------------------------------------------- riders

    /** Unassigned food orders ready for a rider at restaurants inside the bounding box (oldest first). */
    @Query("""
            select o from FoodOrder o join fetch o.vendor v
            where o.status in :statuses and o.deliveryPerson is null
              and v.latitude between :minLatitude and :maxLatitude
              and v.longitude between :minLongitude and :maxLongitude
            order by o.placedAt, o.id
            """)
    List<FoodOrder> findDispatchable(@Param("statuses") Collection<FoodOrderStatus> statuses,
                                     @Param("minLatitude") BigDecimal minLatitude,
                                     @Param("maxLatitude") BigDecimal maxLatitude,
                                     @Param("minLongitude") BigDecimal minLongitude,
                                     @Param("maxLongitude") BigDecimal maxLongitude,
                                     Pageable pageable);

    long countByDeliveryPersonIdAndStatusIn(UUID deliveryPersonId, Collection<FoodOrderStatus> statuses);

    @EntityGraph(attributePaths = "vendor")
    Page<FoodOrder> findByDeliveryPersonIdAndStatusIn(UUID deliveryPersonId, Collection<FoodOrderStatus> statuses,
                                                      Pageable pageable);

    Optional<FoodOrder> findByIdAndDeliveryPersonId(UUID id, UUID deliveryPersonId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from FoodOrder o where o.id = :id and o.deliveryPerson.id = :deliveryPersonId")
    Optional<FoodOrder> findByIdAndDeliveryPersonIdForUpdate(@Param("id") UUID id,
                                                            @Param("deliveryPersonId") UUID deliveryPersonId);

    /** {@code [deliveries, payout total, cash collected (COD)]} of delivered food orders in [from, to). */
    @Query("""
            select count(o), sum(o.riderPayout),
                   sum(case when o.paymentMethod = com.delivery.order.model.PaymentMethod.CASH_ON_DELIVERY
                            then o.totalAmount else 0 end)
            from FoodOrder o
            where o.deliveryPerson.id = :deliveryPersonId
              and o.status = com.delivery.order.model.FoodOrderStatus.DELIVERED
              and o.deliveredAt >= :from and o.deliveredAt < :to
            """)
    List<Object[]> earnings(@Param("deliveryPersonId") UUID deliveryPersonId, @Param("from") Instant from,
                            @Param("to") Instant to);

    /** {@code [status, count]} over all food orders (admin dashboard). */
    @Query("select o.status, count(o) from FoodOrder o group by o.status")
    List<Object[]> countByStatus();
}


