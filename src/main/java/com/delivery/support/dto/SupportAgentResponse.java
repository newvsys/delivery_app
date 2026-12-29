package com.delivery.support.dto;

import com.delivery.support.model.AgentAvailability;

import java.time.Instant;
import java.util.UUID;

/** Support agent profile with the current number of assigned chats. */
public record SupportAgentResponse(UUID userId, String displayName, AgentAvailability availability,
                                   int maxConcurrentChats, long activeChats, Instant lastSeenAt,
                                   Instant lastAssignedAt) {
}

