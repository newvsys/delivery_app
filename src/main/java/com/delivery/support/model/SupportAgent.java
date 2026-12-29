package com.delivery.support.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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

/** Support desk profile of a user with role SUPPORT_AGENT (or ADMIN). Keyed by the user id. */
@Entity
@Table(name = "support_agents")
@Getter
@Setter
@NoArgsConstructor
public class SupportAgent {

    @Id
    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "display_name", nullable = false, length = 100)
    private String displayName;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "availability", nullable = false, length = 20)
    private AgentAvailability availability = AgentAvailability.OFFLINE;

    @Column(name = "max_concurrent_chats", nullable = false)
    private int maxConcurrentChats;

    @Column(name = "last_seen_at")
    private Instant lastSeenAt;

    @Column(name = "last_assigned_at")
    private Instant lastAssignedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** Wrapper type: a null version tells Spring Data the (assigned-id) entity is new. */
    @Version
    @Column(name = "version", nullable = false)
    private Long version;
}

