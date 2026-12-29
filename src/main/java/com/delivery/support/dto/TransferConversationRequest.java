package com.delivery.support.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/** Hands a conversation over to another support agent. */
public record TransferConversationRequest(@NotNull UUID agentUserId, @Size(max = 300) String note) {
}

