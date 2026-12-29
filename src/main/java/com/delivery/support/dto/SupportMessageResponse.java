package com.delivery.support.dto;

import com.delivery.support.model.QuickReply;
import com.delivery.support.model.SenderType;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** A chat message as shown in the web / Android / iOS chat UI. */
public record SupportMessageResponse(
        @Schema(description = "Ascending id; use as afterId / beforeId cursor and for read receipts") Long id,
        UUID conversationId,
        SenderType senderType,
        UUID senderId,
        String senderName,
        String body,
        Attachment attachment,
        @Schema(description = "Buttons offered by the chatbot (only on BOT messages)") List<QuickReply> quickReplies,
        String clientMessageId,
        Instant createdAt) {

    /** Chat attachment; {@code url} is short-lived (signed) - refetch the messages for a fresh one. */
    public record Attachment(UUID fileId, String url, String contentType, long sizeBytes, String filename) {
    }
}

