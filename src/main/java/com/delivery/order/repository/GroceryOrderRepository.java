package com.delivery.order.repository;

import com.delivery.order.model.GroceryOrder;
import com.delivery.order.model.GroceryOrderStatus;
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

public interface GroceryOrderRepository extends JpaRepository<GroceryOrder, UUID>,
        JpaSpecificationExecutor<GroceryOrder> {

    Optional<GroceryOrder> findByIdAndCustomerId(UUID id, UUID customerId);

    @EntityGraph(attributePaths = "center")
    Page<GroceryOrder> findByCustomerId(UUID customerId, Pageable pageable);

    @EntityGraph(attributePaths = "center")
    Page<GroceryOrder> findByCustomerIdAndStatus(UUID customerId, GroceryOrderStatus status, Pageable pageable);

    /** Row lock; serializes payment callbacks, webhooks, cancellation and expiry of one order. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from GroceryOrder o where o.id = :id")
    Optional<GroceryOrder> findByIdForUpdate(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from GroceryOrder o where o.id = :id and o.customer.id = :customerId")
    Optional<GroceryOrder> findByIdAndCustomerIdForUpdate(@Param("id") UUID id, @Param("customerId") UUID customerId);

    /** Ids of unpaid online orders whose payment window has passed (oldest first). */
    @Query("""
            select o.id from GroceryOrder o
            where o.status = com.delivery.order.model.GroceryOrderStatus.PAYMENT_PENDING and o.paymentExpiresAt < :now
            order by o.paymentExpiresAt
            """)
    List<UUID> findPaymentExpiredIds(@Param("now") Instant now, Pageable pageable);

    // ---------------------------------------------------------------- fulfilment center

    Optional<GroceryOrder> findByIdAndCenterId(UUID id, UUID centerId);

    Page<GroceryOrder> findByCenterIdAndStatusIn(UUID centerId, Collection<GroceryOrderStatus> statuses,
                                                 Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from GroceryOrder o where o.id = :id and o.center.id = :centerId")
    Optional<GroceryOrder> findByIdAndCenterIdForUpdate(@Param("id") UUID id, @Param("centerId") UUID centerId);

    // ---------------------------------------------------------------- riders

    /** Unassigned orders ready for a rider at stores inside the bounding box (oldest first). */
    @Query("""
            select o from GroceryOrder o join fetch o.center c
            where o.status in :statuses and o.deliveryPerson is null
              and c.latitude between :minLatitude and :maxLatitude
              and c.longitude between :minLongitude and :maxLongitude
            order by o.placedAt, o.id
            """)
    List<GroceryOrder> findDispatchable(@Param("statuses") Collection<GroceryOrderStatus> statuses,
                                        @Param("minLatitude") BigDecimal minLatitude,
                                        @Param("maxLatitude") BigDecimal maxLatitude,
                                        @Param("minLongitude") BigDecimal minLongitude,
                                        @Param("maxLongitude") BigDecimal maxLongitude,
                                        Pageable pageable);

    long countByDeliveryPersonIdAndStatusIn(UUID deliveryPersonId, Collection<GroceryOrderStatus> statuses);

    @EntityGraph(attributePaths = "center")
    Page<GroceryOrder> findByDeliveryPersonIdAndStatusIn(UUID deliveryPersonId, Collection<GroceryOrderStatus> statuses,
                                                         Pageable pageable);

    Optional<GroceryOrder> findByIdAndDeliveryPersonId(UUID id, UUID deliveryPersonId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from GroceryOrder o where o.id = :id and o.deliveryPerson.id = :deliveryPersonId")
    Optional<GroceryOrder> findByIdAndDeliveryPersonIdForUpdate(@Param("id") UUID id,
                                                               @Param("deliveryPersonId") UUID deliveryPersonId);

    /** {@code [deliveries, payout total, cash collected (COD)]} of delivered orders in [from, to). */
    @Query("""
            select count(o), sum(o.riderPayout),
                   sum(case when o.paymentMethod = com.delivery.order.model.PaymentMethod.CASH_ON_DELIVERY
                            then o.totalAmount else 0 end)
            from GroceryOrder o
            where o.deliveryPerson.id = :deliveryPersonId
              and o.status = com.delivery.order.model.GroceryOrderStatus.DELIVERED
              and o.deliveredAt >= :from and o.deliveredAt < :to
            """)
    List<Object[]> earnings(@Param("deliveryPersonId") UUID deliveryPersonId, @Param("from") Instant from,
                            @Param("to") Instant to);

    /** {@code [status, count]} over all grocery orders (admin dashboard). */
    @Query("select o.status, count(o) from GroceryOrder o group by o.status")
    List<Object[]> countByStatus();
}

