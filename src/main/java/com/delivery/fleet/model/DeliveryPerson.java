package com.delivery.fleet.model;

import com.delivery.customer.model.Gender;
import com.delivery.storage.model.StoredFile;
import com.delivery.user.model.User;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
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
import java.time.LocalDate;
import java.util.UUID;

/** Individual rider. Login details live in {@link User} (role DELIVERY_PERSON). */
@Entity
@Table(name = "delivery_persons")
@Getter
@Setter
@NoArgsConstructor
public class DeliveryPerson {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true, updatable = false)
    private User user;

    @Column(name = "date_of_birth", nullable = false)
    private LocalDate dateOfBirth;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "gender", length = 20)
    private Gender gender;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "engagement_type", nullable = false, length = 20, updatable = false)
    private EngagementType engagementType = EngagementType.PARTNER;

    @Embedded
    private PostalAddress address = new PostalAddress();

    @Column(name = "emergency_contact_name", length = 100)
    private String emergencyContactName;

    @Column(name = "emergency_contact_phone", length = 20)
    private String emergencyContactPhone;

    @Embedded
    private BankAccount bankAccount;

    /** Public profile photo (Cloudinary). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "profile_photo_file_id")
    private StoredFile profilePhoto;

    /** Cloudinary URL of {@link #profilePhoto}, kept in sync by {@link #setProfilePhoto}. */
    @Setter(AccessLevel.NONE)
    @Column(name = "profile_photo_url", length = 1000)
    private String profilePhotoUrl;

    public void setProfilePhoto(StoredFile profilePhoto) {
        this.profilePhoto = profilePhoto;
        this.profilePhotoUrl = profilePhoto == null ? null : profilePhoto.getSecureUrl();
    }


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

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "availability_status", nullable = false, length = 20)
    private AvailabilityStatus availabilityStatus = AvailabilityStatus.OFFLINE;

    @Column(name = "current_latitude", precision = 9, scale = 6)
    private BigDecimal currentLatitude;

    @Column(name = "current_longitude", precision = 9, scale = 6)
    private BigDecimal currentLongitude;

    @Column(name = "last_location_at")
    private Instant lastLocationAt;

    @Column(name = "rating", precision = 3, scale = 2)
    private BigDecimal rating;

    @Column(name = "total_deliveries", nullable = false)
    private int totalDeliveries;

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
}

