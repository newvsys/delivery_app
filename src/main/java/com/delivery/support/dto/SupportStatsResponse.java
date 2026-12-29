package com.delivery.support.dto;

import com.delivery.support.model.ConversationStatus;

import java.util.Map;

/** Support desk dashboard numbers for administrators. */
public record SupportStatsResponse(Map<ConversationStatus, Long> conversationsByStatus,
                                   long waitingForAgent,
                                   long onlineAgents,
                                   long awayAgents,
                                   Double averageRating,
                                   long ratedConversations) {
}

