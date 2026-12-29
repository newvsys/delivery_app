package com.delivery.support.model;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Button offered by the chatbot. Apps render {@code label}; when tapped they send the {@code payload} back as
 * {@code quickReplyPayload} (and may show the label as the user's message).
 */
public record QuickReply(
        @Schema(example = "Track my order") String label,
        @Schema(example = "ORDER_STATUS") String payload) {

    public static QuickReply of(String label, String payload) {
        return new QuickReply(label, payload);
    }
}

