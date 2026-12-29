package com.delivery.support.model;

import com.delivery.order.model.OrderType;
import com.delivery.user.model.Role;
import com.delivery.user.model.User;
import jakarta.persistence.Column;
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
 * One live support chat between a user (customer, rider, merchant) and the chatbot / a human support agent.
 * Unread counters and read pointers are kept per side so list screens need no extra queries.
 */
@Entity
@Table(name = "support_conversations")
@Getter
@Setter
@NoArgsConstructor
public class SupportConversation {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "requester_id", nullable = false, updatable = false)
    private User requester;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "requester_role", nullable = false, length = 30, updatable = false)
    private Role requesterRole;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "channel", nullable = false, length = 20)
    private ChatChannel channel;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "category", nullable = false, length = 30)
    private SupportCategory category;

    @Column(name = "subject", length = 150)
    private String subject;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 30)
    private ConversationStatus status;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "order_type", length = 20)
    private OrderType orderType;

    @Column(name = "order_id")
    private UUID orderId;

    /** Set only when the order was verified to belong to the requester. */
    @Column(name = "order_number", length = 20)
    private String orderNumber;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assigned_agent_id")
    private User assignedAgent;

    /** Consecutive messages the chatbot did not understand. */
    @Column(name = "bot_fallback_count", nullable = false)
    private int botFallbackCount;

    @Column(name = "requester_unread_count", nullable = false)
    private int requesterUnreadCount;

    @Column(name = "agent_unread_count", nullable = false)
    private int agentUnreadCount;

    @Column(name = "requester_last_read_message_id", nullable = false)
    private long requesterLastReadMessageId;

    @Column(name = "agent_last_read_message_id", nullable = false)
    private long agentLastReadMessageId;

    @Column(name = "last_message_id", nullable = false)
    private long lastMessageId;

    @Column(name = "last_message_at", nullable = false)
    private Instant lastMessageAt;

    @Column(name = "last_message_preview", length = 200)
    private String lastMessagePreview;

    @Column(name = "handoff_requested_at")
    private Instant handoffRequestedAt;

    @Column(name = "assigned_at")
    private Instant assignedAt;

    @Column(name = "first_agent_response_at")
    private Instant firstAgentResponseAt;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @Column(name = "closed_at")
    private Instant closedAt;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "closed_by", length = 20)
    private ClosedBy closedBy;

    @Column(name = "rating")
    private Integer rating;

    @Column(name = "rating_comment", length = 500)
    private String ratingComment;

    @Column(name = "rated_at")
    private Instant ratedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    public boolean isRequester(UUID userId) {
        return requester.getId().equals(userId);
    }

    public boolean isAssignedTo(UUID userId) {
        return assignedAgent != null && assignedAgent.getId().equals(userId);
    }
}

