package com.delivery.notification.dto;

/** Number of devices FCM accepted the push for (0 = nobody has a registered device). */
public record PushSendResponse(int devices) {
}

