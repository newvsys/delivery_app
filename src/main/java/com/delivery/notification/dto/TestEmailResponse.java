package com.delivery.notification.dto;

/** Result of a test e-mail: MSG91 accepted the request (delivery itself is asynchronous at MSG91). */
public record TestEmailResponse(boolean accepted, String email, String templateId) {
}

