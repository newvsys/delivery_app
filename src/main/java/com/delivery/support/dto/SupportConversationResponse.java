package com.delivery.support.dto;

import com.delivery.order.model.OrderType;
import com.delivery.support.model.ChatChannel;
import com.delivery.support.model.ClosedBy;
import com.delivery.support.model.ConversationStatus;
import com.delivery.support.model.SupportCategory;
import com.delivery.user.model.Role;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.UUID;

/**
 * Support conversation summary. {@code unreadCount} is from the viewer's side (requester or agent);
 * {@code otherSideLastReadMessageId} drives "seen" ticks in the chat UI.
 */
public record SupportConversationResponse(
        UUID id,
        ConversationStatus status,
        SupportCategory category,
        ChatChannel channel,
        String subject,
        OrderType orderType,
        UUID orderId,
        String orderNumber,
        Participant requester,
        Participant agent,
        int unreadCount,
        @Schema(description = "Newest message id the other side has read") long otherSideLastReadMessageId,
        long lastMessageId,
        Instant lastMessageAt,
        String lastMessagePreview,
        Instant handoffRequestedAt,
        Instant assignedAt,
        Instant resolvedAt,
        Instant closedAt,
        ClosedBy closedBy,
        Integer rating,
        String ratingComment,
        boolean canRate,
        Instant createdAt) {

    /** Requester or agent; for the requester's view the agent's id, email and phone are not exposed. */
    public record Participant(UUID userId, String name, Role role, String email, String phone) {
    }
}

