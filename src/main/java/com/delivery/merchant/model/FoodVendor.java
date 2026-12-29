package com.delivery.merchant.model;

import com.delivery.storage.model.StoredFile;
import com.delivery.user.model.User;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Food delivery: a restaurant / cloud kitchen / cafe outlet. Login details live in {@link User} (role FOOD_VENDOR).
 */
@Entity
@Table(name = "food_vendors")
@Getter
@Setter
@NoArgsConstructor
public class FoodVendor extends MerchantBusiness {

    /** Name shown to customers. */
    @Column(name = "outlet_name", nullable = false, length = 150)
    private String outletName;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "vendor_type", nullable = false, length = 30)
    private FoodVendorType vendorType;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "food_preference", nullable = false, length = 20)
    private FoodPreference foodPreference;

    @Convert(converter = StringListConverter.class)
    @Column(name = "cuisines", nullable = false, length = 500)
    private List<String> cuisines = new ArrayList<>();

    @Column(name = "avg_preparation_minutes", nullable = false)
    private int avgPreparationMinutes;

    @Column(name = "min_order_amount", precision = 10, scale = 2)
    private BigDecimal minOrderAmount;

    @Column(name = "packaging_charge", precision = 10, scale = 2)
    private BigDecimal packagingCharge;

    /** Public logo image (Cloudinary). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "logo_file_id")
    private StoredFile logo;

    /** Cloudinary URL of {@link #logo}, kept in sync by {@link #setLogo}. */
    @Setter(AccessLevel.NONE)
    @Column(name = "logo_url", length = 1000)
    private String logoUrl;

    /** Public cover image (Cloudinary). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cover_image_file_id")
    private StoredFile coverImage;

    /** Cloudinary URL of {@link #coverImage}, kept in sync by {@link #setCoverImage}. */
    @Setter(AccessLevel.NONE)
    @Column(name = "cover_image_url", length = 1000)
    private String coverImageUrl;

    public void setLogo(StoredFile logo) {
        this.logo = logo;
        this.logoUrl = logo == null ? null : logo.getSecureUrl();
    }

    public void setCoverImage(StoredFile coverImage) {
        this.coverImage = coverImage;
        this.coverImageUrl = coverImage == null ? null : coverImage.getSecureUrl();
    }
}

