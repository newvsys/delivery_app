package com.delivery.merchant.model;

import com.delivery.storage.model.StoredFile;
import com.delivery.user.model.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * Instant grocery: a dark store / grocery fulfilment center that picks and packs orders for a delivery radius.
 * Login details of the center manager live in {@link User} (role FULFILMENT_CENTER).
 */
@Entity
@Table(name = "fulfilment_centers")
@Getter
@Setter
@NoArgsConstructor
public class FulfilmentCenter extends MerchantBusiness {

    /** Public / operational code, e.g. FCX7K2M9. */
    @Column(name = "center_code", nullable = false, unique = true, length = 12, updatable = false)
    private String centerCode;

    @Column(name = "center_name", nullable = false, length = 150)
    private String centerName;

    /** Delivery radius served from this center. */
    @Column(name = "service_radius_km", nullable = false, precision = 4, scale = 1)
    private BigDecimal serviceRadiusKm;

    @Column(name = "storage_area_sq_ft", nullable = false)
    private int storageAreaSqFt;

    @Column(name = "has_chilled_storage", nullable = false)
    private boolean hasChilledStorage;

    @Column(name = "has_frozen_storage", nullable = false)
    private boolean hasFrozenStorage;

    /** Target time from order to dispatch (picking + packing). */
    @Column(name = "avg_dispatch_minutes", nullable = false)
    private int avgDispatchMinutes;

    @Column(name = "max_orders_per_hour")
    private Integer maxOrdersPerHour;

    /** Public storefront / center photo (Cloudinary). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "image_file_id")
    private StoredFile image;

    /** Cloudinary URL of {@link #image}, kept in sync by {@link #setImage}. */
    @Setter(AccessLevel.NONE)
    @Column(name = "image_url", length = 1000)
    private String imageUrl;

    public void setImage(StoredFile image) {
        this.image = image;
        this.imageUrl = image == null ? null : image.getSecureUrl();
    }
}

