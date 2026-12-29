package com.delivery.order.repository;

import com.delivery.order.model.FoodCart;
import com.delivery.order.model.FoodCartItem;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FoodCartRepository extends JpaRepository<FoodCart, UUID> {

    /** Cart with its lines, dishes and portions (for display / editing). */
    @EntityGraph(attributePaths = {"items", "items.menuItem", "items.menuItem.category", "items.variant"})
    Optional<FoodCart> findByCustomerId(UUID customerId);

    /** Cart only; lines are loaded separately at checkout. */
    @Query("select c from FoodCart c where c.customer.id = :customerId")
    Optional<FoodCart> findBareByCustomerId(@Param("customerId") UUID customerId);

    @Query("""
            select i from FoodCartItem i join fetch i.menuItem m join fetch m.category left join fetch i.variant
            where i.cart.id = :cartId order by i.addedAt, i.id
            """)
    List<FoodCartItem> findItems(@Param("cartId") UUID cartId);

    @Modifying(flushAutomatically = true, clearAutomatically = false)
    @Query("delete from FoodCartItem i where i.cart.id = :cartId")
    void deleteItems(@Param("cartId") UUID cartId);
}


