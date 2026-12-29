package com.delivery.menu.model;

import com.delivery.merchant.model.FoodVendor;
import com.delivery.merchant.model.StringListConverter;
import com.delivery.storage.model.StoredFile;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * A dish / product on a food vendor's menu. {@code price} is the selling price, {@code mrp} the optional
 * strike-through price. Items with variants (Half / Full, Regular / Large, 500 ml / 1 L) take their price from
 * the default variant.
 */
@Entity
@Table(name = "menu_items")
@Getter
@Setter
@NoArgsConstructor
public class MenuItem {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vendor_id", nullable = false, updatable = false)
    private FoodVendor vendor;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private MenuCategory category;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Column(name = "description", length = 500)
    private String description;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "food_type", nullable = false, length = 10)
    private FoodType foodType;

    @Column(name = "price", nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    @Column(name = "mrp", precision = 10, scale = 2)
    private BigDecimal mrp;

    /** Number of people the portion serves. */
    @Column(name = "serves")
    private Integer serves;

    /** Overrides the outlet's average preparation time for this item. */
    @Column(name = "preparation_minutes")
    private Integer preparationMinutes;

    /** Free-form labels, e.g. "Spicy", "Chef's special", "Jain". */
    @Convert(converter = StringListConverter.class)
    @Column(name = "tags", length = 300)
    private List<String> tags = new ArrayList<>();

    @Column(name = "bestseller", nullable = false)
    private boolean bestseller;

    @Column(name = "recommended", nullable = false)
    private boolean recommended;

    /** Toggled by the vendor when the dish is sold out; shown as "Out of stock" to customers. */
    @Column(name = "in_stock", nullable = false)
    private boolean inStock = true;

    /** Hidden items are not shown to customers at all. */
    @Column(name = "active", nullable = false)
    private boolean active = true;

    @Column(name = "display_order", nullable = false)
    private int displayOrder;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "image_file_id")
    private StoredFile image;

    @Setter(AccessLevel.NONE)
    @Column(name = "image_url", length = 1000)
    private String imageUrl;

    @OneToMany(mappedBy = "item", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("displayOrder ASC")
    @BatchSize(size = 50)
    private List<MenuItemVariant> variants = new ArrayList<>();

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    public void setImage(StoredFile image) {
        this.image = image;
        this.imageUrl = image == null ? null : image.getSecureUrl();
    }

    /** Orderable when listed, in stock and (if it has variants) at least one variant is in stock. */
    public boolean isAvailable() {
        return active && inStock && (variants.isEmpty() || variants.stream().anyMatch(MenuItemVariant::isInStock));
    }
}



