package com.delivery.support.dto;

import com.delivery.order.model.OrderType;
import com.delivery.support.model.ChatChannel;
import com.delivery.support.model.SupportCategory;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/** Starts a support chat. The chatbot greets the user and answers {@code message} right away. */
public record StartConversationRequest(
        @Schema(description = "Client app: WEB / ANDROID / IOS; default WEB") ChatChannel channel,
        @Schema(description = "Topic; default OTHER") SupportCategory category,
        @Size(max = 150) String subject,
        @Schema(description = "Order the chat is about (optional; FOOD or GROCERY)") OrderType orderType,
        UUID orderId,
        @Schema(description = "First message (optional)") @Size(max = 4000) String message,
        @Schema(description = "Client generated id of the first message (idempotent retries)") @Size(max = 64)
        String clientMessageId,
        @Schema(description = "Skip the chatbot and queue for a human agent right away") boolean requestAgent) {
}

