package com.delivery.order.repository;

import com.delivery.order.model.GroceryCart;
import com.delivery.order.model.GroceryCartItem;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface GroceryCartRepository extends JpaRepository<GroceryCart, UUID> {

    /** Cart with its items and products (for display / editing). */
    @EntityGraph(attributePaths = {"items", "items.product"})
    Optional<GroceryCart> findByCustomerId(UUID customerId);

    /** Cart only; items and products are not loaded (checkout locks the products itself). */
    @Query("select c from GroceryCart c where c.customer.id = :customerId")
    Optional<GroceryCart> findBareByCustomerId(@Param("customerId") UUID customerId);

    @Query("select i from GroceryCartItem i where i.cart.id = :cartId order by i.addedAt, i.id")
    List<GroceryCartItem> findItems(@Param("cartId") UUID cartId);

    @Modifying(flushAutomatically = true, clearAutomatically = false)
    @Query("delete from GroceryCartItem i where i.cart.id = :cartId")
    void deleteItems(@Param("cartId") UUID cartId);
}

