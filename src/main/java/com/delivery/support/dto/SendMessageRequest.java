package com.delivery.support.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * A chat message: text, an attachment (upload with purpose CHAT_ATTACHMENT first) and / or a tapped chatbot
 * quick reply. Same payload over REST and STOMP.
 */
public record SendMessageRequest(
        @Size(max = 4000) String body,
        @Schema(description = "fileId of an upload with purpose CHAT_ATTACHMENT") UUID attachmentFileId,
        @Schema(description = "payload of a tapped chatbot quick reply, e.g. ORDER_STATUS") @Size(max = 50)
        String quickReplyPayload,
        @Schema(description = "Client generated unique id; a retry with the same id returns the stored message")
        @Size(max = 64) String clientMessageId) {

    @Schema(hidden = true)
    @AssertTrue(message = "body, attachmentFileId or quickReplyPayload is required")
    public boolean isNotEmpty() {
        return (body != null && !body.isBlank()) || attachmentFileId != null
                || (quickReplyPayload != null && !quickReplyPayload.isBlank());
    }
}

