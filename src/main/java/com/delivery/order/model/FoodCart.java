package com.delivery.order.model;

import com.delivery.customer.model.Customer;
import com.delivery.merchant.model.FoodVendor;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * The customer's food cart; all its dishes come from one food vendor ({@code vendor}). Independent of the grocery
 * cart, so food and grocery are always checked out as separate orders.
 */
@Entity
@Table(name = "food_carts")
@Getter
@Setter
@NoArgsConstructor
public class FoodCart {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false, unique = true, updatable = false)
    private Customer customer;

    /** Restaurant of the dishes in the cart; null while the cart is empty. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "vendor_id")
    private FoodVendor vendor;

    @OneToMany(mappedBy = "cart", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("addedAt ASC, id ASC")
    private List<FoodCartItem> items = new ArrayList<>();

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    /** Line of the dish in the given portion (variant id null for dishes without variants). */
    public Optional<FoodCartItem> findLine(UUID menuItemId, UUID variantId) {
        return items.stream()
                .filter(i -> i.getMenuItem().getId().equals(menuItemId)
                        && Objects.equals(i.getVariant() == null ? null : i.getVariant().getId(), variantId))
                .findFirst();
    }

    public Optional<FoodCartItem> findLine(UUID cartItemId) {
        return items.stream().filter(i -> i.getId().equals(cartItemId)).findFirst();
    }
}


