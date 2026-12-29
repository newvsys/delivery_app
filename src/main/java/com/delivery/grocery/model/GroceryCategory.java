package com.delivery.grocery.model;

import com.delivery.merchant.model.FulfilmentCenter;
import com.delivery.storage.model.StoredFile;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

/**
 * A shelf / aisle of a fulfilment center's grocery catalog, e.g. "Dairy, Bread & Eggs" with the subcategory
 * "Milk". Only one level of subcategories is allowed.
 */
@Entity
@Table(name = "grocery_categories")
@Getter
@Setter
@NoArgsConstructor
public class GroceryCategory {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "center_id", nullable = false, updatable = false)
    private FulfilmentCenter center;

    /** Null for a top-level category. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_id")
    private GroceryCategory parent;

    @Setter(AccessLevel.NONE)
    @Column(name = "name", nullable = false, length = 100)
    private String name;

    /** Normalised name for the per-center uniqueness constraint; kept in sync by {@link #setName}. */
    @Setter(AccessLevel.NONE)
    @Column(name = "name_key", nullable = false, length = 100)
    private String nameKey;

    @Column(name = "description", length = 300)
    private String description;

    @Column(name = "display_order", nullable = false)
    private int displayOrder;

    /** Hidden categories (with their subcategories and products) are not shown to customers. */
    @Column(name = "active", nullable = false)
    private boolean active = true;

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

    public void setName(String name) {
        this.name = name;
        this.nameKey = keyOf(name);
    }

    public void setImage(StoredFile image) {
        this.image = image;
        this.imageUrl = image == null ? null : image.getSecureUrl();
    }

    /** Id of the parent category without loading it (null for top-level categories). */
    public UUID getParentId() {
        return parent == null ? null : parent.getId();
    }

    public static String keyOf(String name) {
        return name == null ? null : name.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }
}

