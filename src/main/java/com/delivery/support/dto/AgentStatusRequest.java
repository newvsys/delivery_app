package com.delivery.support.dto;

import com.delivery.support.model.AgentAvailability;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** Agent goes ONLINE / AWAY / OFFLINE and optionally changes how many chats they handle at once. */
public record AgentStatusRequest(@NotNull AgentAvailability availability,
                                 @Min(1) @Max(20) Integer maxConcurrentChats) {
}

