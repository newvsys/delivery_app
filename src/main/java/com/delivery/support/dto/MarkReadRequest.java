package com.delivery.support.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Read receipt; without {@code lastReadMessageId} everything up to the newest message is marked read. */
public record MarkReadRequest(@Schema(description = "Id of the newest message the user has seen") Long lastReadMessageId) {
}

