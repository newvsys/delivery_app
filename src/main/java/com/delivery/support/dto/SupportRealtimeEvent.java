package com.delivery.support.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.UUID;

/**
 * Frame pushed over STOMP to {@code /user/queue/support} (and {@code /topic/support.queue} for agents).
 * Clients switch on {@code type}:
 * <ul>
 *     <li>{@code MESSAGE_CREATED} - data: {@link SupportMessageResponse}</li>
 *     <li>{@code CONVERSATION_UPDATED} - data: {@link SupportConversationResponse} (status, agent, unread, ...)</li>
 *     <li>{@code TYPING} - data: {@link Typing}</li>
 *     <li>{@code READ} - data: {@link Read}</li>
 * </ul>
 */
public record SupportRealtimeEvent(
        @Schema(example = "MESSAGE_CREATED") String type,
        UUID conversationId,
        Instant at,
        Object data) {

    public static final String MESSAGE_CREATED = "MESSAGE_CREATED";
    public static final String CONVERSATION_UPDATED = "CONVERSATION_UPDATED";
    public static final String TYPING = "TYPING";
    public static final String READ = "READ";

    public record Typing(UUID userId, String name, boolean agent, boolean typing) {
    }

    public record Read(UUID userId, boolean agent, long lastReadMessageId) {
    }
}

