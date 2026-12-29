package com.delivery.order.model;

import com.delivery.menu.model.MenuItem;
import com.delivery.menu.model.MenuItemVariant;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** A dish (in one portion / variant) in the food cart. */
@Entity
@Table(name = "food_cart_items")
@Getter
@Setter
@NoArgsConstructor
public class FoodCartItem {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cart_id", nullable = false, updatable = false)
    private FoodCart cart;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "menu_item_id", nullable = false, updatable = false)
    private MenuItem menuItem;

    /** Null for dishes without variants. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "variant_id", updatable = false)
    private MenuItemVariant variant;

    @Column(name = "quantity", nullable = false)
    private int quantity;

    @CreationTimestamp
    @Column(name = "added_at", nullable = false, updatable = false)
    private Instant addedAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** Live selling price of the chosen portion. */
    public BigDecimal unitPrice() {
        return variant != null ? variant.getPrice() : menuItem.getPrice();
    }

    /** Orderable right now: dish listed (item and category active), in stock, and the portion in stock. */
    public boolean isAvailable() {
        return menuItem.isActive() && menuItem.isInStock() && menuItem.getCategory().isActive()
                && (variant == null ? menuItem.getVariants().isEmpty() : variant.isInStock());
    }
}


