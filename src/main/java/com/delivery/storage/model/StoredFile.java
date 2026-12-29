package com.delivery.storage.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

/**
 * A file stored in Cloudinary (image or document). Uploaded files start PENDING and are owned either by a
 * phone verification (uploads made during registration, before the account exists) or by a user; they become
 * ATTACHED once a registration / document / profile references them.
 */
@Entity
@Table(name = "stored_files")
@Getter
@Setter
@NoArgsConstructor
public class StoredFile {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "purpose", nullable = false, length = 30)
    private FilePurpose purpose;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 20)
    private StoredFileStatus status = StoredFileStatus.PENDING;

    @Column(name = "provider", nullable = false, length = 20)
    private String provider;

    @Column(name = "public_id", nullable = false, length = 255)
    private String publicId;

    /** Cloudinary resource type: {@code image} or {@code raw}. */
    @Column(name = "resource_type", nullable = false, length = 10)
    private String resourceType;

    /** Cloudinary delivery type: {@code upload} (public) or {@code authenticated} (private). */
    @Column(name = "delivery_type", nullable = false, length = 20)
    private String deliveryType;

    @Column(name = "format", length = 10)
    private String format;

    /** Permanent URL; for private files it is not accessible without a signature. */
    @Column(name = "secure_url", nullable = false, length = 1000)
    private String secureUrl;

    @Column(name = "content_type", nullable = false, length = 50)
    private String contentType;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    @Column(name = "original_filename", length = 255)
    private String originalFilename;

    @Column(name = "owner_user_id")
    private UUID ownerUserId;

    @Column(name = "phone_verification_id")
    private UUID phoneVerificationId;

    @Column(name = "attached_at")
    private Instant attachedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    public boolean isPrivateFile() {
        return purpose.isPrivate();
    }
}

