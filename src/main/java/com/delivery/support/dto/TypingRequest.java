package com.delivery.support.dto;

/** Typing indicator sent over STOMP; forwarded to the other side of the conversation. */
public record TypingRequest(boolean typing) {
}

