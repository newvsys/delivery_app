package com.delivery.grocery.model;

import com.delivery.menu.model.FoodType;
import com.delivery.merchant.model.FulfilmentCenter;
import com.delivery.merchant.model.StringListConverter;
import com.delivery.storage.model.StoredFile;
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
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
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
 * A product (SKU) stocked by a fulfilment center: one pack size of one brand, e.g. "Amul Taaza Toned Milk 500 ml".
 * {@code price} is the selling price, {@code mrp} the printed maximum retail price, {@code stockQuantity} the
 * units on hand.
 */
@Entity
@Table(name = "grocery_products")
@Getter
@Setter
@NoArgsConstructor
public class GroceryProduct {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "center_id", nullable = false, updatable = false)
    private FulfilmentCenter center;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private GroceryCategory category;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Column(name = "brand", length = 100)
    private String brand;

    @Column(name = "description", length = 1000)
    private String description;

    /** Center's stock keeping unit code, unique per center (upper case). */
    @Column(name = "sku", nullable = false, length = 40)
    private String sku;

    /** EAN / UPC barcode on the pack. */
    @Column(name = "barcode", length = 20)
    private String barcode;

    @Column(name = "quantity_value", nullable = false, precision = 10, scale = 3)
    private BigDecimal quantityValue;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "unit", nullable = false, length = 10)
    private QuantityUnit unit;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "storage_type", nullable = false, length = 10)
    private StorageType storageType;

    /** Veg / non-veg / egg marker for food products; null for non-food (household, personal care, ...). */
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "food_type", length = 10)
    private FoodType foodType;

    @Column(name = "price", nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    @Column(name = "mrp", precision = 10, scale = 2)
    private BigDecimal mrp;

    @Column(name = "stock_quantity", nullable = false)
    private int stockQuantity;

    /** At or below this quantity the product is "low stock" (shown as "Only few left" to customers). */
    @Column(name = "low_stock_threshold", nullable = false)
    private int lowStockThreshold = 5;

    /** Max units per customer order (null = limited by stock only). */
    @Column(name = "max_per_order")
    private Integer maxPerOrder;

    @Convert(converter = StringListConverter.class)
    @Column(name = "tags", length = 300)
    private List<String> tags = new ArrayList<>();

    /** Hidden products are not shown to customers. */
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

    public boolean isInStock() {
        return stockQuantity > 0;
    }

    public boolean isLowStock() {
        return stockQuantity > 0 && stockQuantity <= lowStockThreshold;
    }

    /** Units a customer can add to one order right now. */
    public int maxOrderQuantity() {
        return maxPerOrder == null ? stockQuantity : Math.min(maxPerOrder, stockQuantity);
    }

    /** Human readable pack size, e.g. "500 g", "1 L", "6 pcs". */
    public String packSize() {
        String amount = quantityValue.stripTrailingZeros().toPlainString();
        String label = unit == QuantityUnit.PIECE && quantityValue.compareTo(BigDecimal.ONE) > 0 ? "pcs" : unit.label();
        return amount + " " + label;
    }
}

