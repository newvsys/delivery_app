package com.delivery.merchant.model;

import com.delivery.fleet.model.BankAccount;
import com.delivery.fleet.model.BusinessType;
import com.delivery.fleet.model.PostalAddress;
import com.delivery.fleet.model.VerificationStatus;
import com.delivery.user.model.User;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

/**
 * Columns shared by every business that sells through the platform (food vendors and grocery fulfilment
 * centers): legal / tax details, FSSAI licence, location, operating hours, payout account and KYC status.
 * Login details of the contact person live in {@link User}.
 */
@MappedSuperclass
@Getter
@Setter
public abstract class MerchantBusiness {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true, updatable = false)
    private User user;

    /** Registered legal name of the business. */
    @Column(name = "legal_name", nullable = false, length = 150)
    private String legalName;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "business_type", nullable = false, length = 30)
    private BusinessType businessType;

    /** Not unique: outlets of the same chain share a GSTIN per state. */
    @Column(name = "gstin", length = 15)
    private String gstin;

    @Column(name = "pan", nullable = false, length = 10)
    private String pan;

    /** FSSAI licence / registration number (14 digits); one per premises. */
    @Column(name = "fssai_licence_number", nullable = false, unique = true, length = 14)
    private String fssaiLicenceNumber;

    @Column(name = "fssai_licence_expires_on", nullable = false)
    private LocalDate fssaiLicenceExpiresOn;

    @Embedded
    private PostalAddress address = new PostalAddress();

    @Column(name = "latitude", nullable = false, precision = 9, scale = 6)
    private BigDecimal latitude;

    @Column(name = "longitude", nullable = false, precision = 9, scale = 6)
    private BigDecimal longitude;

    /** Both null = open 24 hours; closing before opening = open past midnight. */
    @Column(name = "opening_time")
    private LocalTime openingTime;

    @Column(name = "closing_time")
    private LocalTime closingTime;

    @Embedded
    private BankAccount bankAccount;

    /** Set by the business itself once approved; only approved businesses can accept orders. */
    @Column(name = "accepting_orders", nullable = false)
    private boolean acceptingOrders;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "verification_status", nullable = false, length = 30)
    private VerificationStatus verificationStatus = VerificationStatus.PENDING;

    @Column(name = "verification_note", length = 500)
    private String verificationNote;

    @Column(name = "verified_at")
    private Instant verifiedAt;

    @Column(name = "verified_by")
    private UUID verifiedBy;

    @Column(name = "terms_accepted_at", nullable = false)
    private Instant termsAcceptedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    public boolean isActive() {
        return verificationStatus == VerificationStatus.ACTIVE;
    }

    /**
     * Open for customers at the given local time: approved, accepting orders and within opening hours
     * (no hours = open 24 hours; closing before opening = open past midnight).
     */
    public boolean isOpenAt(LocalTime now) {
        if (!acceptingOrders || !isActive()) {
            return false;
        }
        if (openingTime == null || closingTime == null) {
            return true;
        }
        return openingTime.isBefore(closingTime)
                ? !now.isBefore(openingTime) && now.isBefore(closingTime)
                : !now.isBefore(openingTime) || now.isBefore(closingTime);
    }
}

