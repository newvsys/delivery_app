package com.delivery.support.model;

/** Who wrote a support message. */
public enum SenderType {
    /** The customer / rider / merchant who opened the conversation. */
    USER,
    /** The automated chatbot. */
    BOT,
    /** A human support agent. */
    AGENT,
    /** Automatic status notes (e.g. "Agent Priya joined the chat"). */
    SYSTEM
}

