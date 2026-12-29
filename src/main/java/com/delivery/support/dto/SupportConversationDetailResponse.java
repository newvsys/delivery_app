package com.delivery.support.dto;

import java.util.List;

/**
 * A conversation together with messages: the newest page when opening a chat, or the messages created by a
 * send (the user's message followed by the chatbot's replies).
 */
public record SupportConversationDetailResponse(SupportConversationResponse conversation,
                                                List<SupportMessageResponse> messages) {
}

