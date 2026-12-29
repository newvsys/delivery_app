package com.delivery.menu.model;

import com.delivery.merchant.model.FoodVendor;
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

/** A section of a food vendor's menu, e.g. "Starters", "Biryani", "Desserts". */
@Entity
@Table(name = "menu_categories")
@Getter
@Setter
@NoArgsConstructor
public class MenuCategory {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vendor_id", nullable = false, updatable = false)
    private FoodVendor vendor;

    @Setter(AccessLevel.NONE)
    @Column(name = "name", nullable = false, length = 100)
    private String name;

    /** Normalised name for the per-vendor uniqueness constraint; kept in sync by {@link #setName}. */
    @Setter(AccessLevel.NONE)
    @Column(name = "name_key", nullable = false, length = 100)
    private String nameKey;

    @Column(name = "description", length = 300)
    private String description;

    @Column(name = "display_order", nullable = false)
    private int displayOrder;

    /** Hidden categories (and their items) are not shown to customers. */
    @Column(name = "active", nullable = false)
    private boolean active = true;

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

    public static String keyOf(String name) {
        return name == null ? null : name.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }
}

