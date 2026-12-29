package com.delivery.support.model;

import java.util.Set;

/**
 * Lifecycle of a support conversation:
 * <pre>
 *   BOT --user asks for a human / bot cannot help--> WAITING_FOR_AGENT --agent assigned / claims--> ASSIGNED
 *   ASSIGNED --agent resolves--> RESOLVED --user writes again--> BOT (or WAITING_FOR_AGENT when the bot is off)
 *   any open status --user closes / inactivity--> CLOSED (final)
 * </pre>
 */
public enum ConversationStatus {
    /** The automated chatbot is answering. */
    BOT,
    /** Handed over; waiting in the queue for a free human agent. */
    WAITING_FOR_AGENT,
    /** A human agent is handling the conversation. */
    ASSIGNED,
    /** The issue was resolved; the user can still reply (reopens) or rate it. */
    RESOLVED,
    /** Final; no more messages. */
    CLOSED;

    /** Conversations that count towards the per-user open conversation limit. */
    public static final Set<ConversationStatus> ACTIVE = Set.of(BOT, WAITING_FOR_AGENT, ASSIGNED);

    public boolean isClosed() {
        return this == CLOSED;
    }

    public boolean isRateable() {
        return this == RESOLVED || this == CLOSED;
    }
}

