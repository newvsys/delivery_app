package com.delivery.support.dto;

import com.delivery.support.model.SupportCategory;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;
import java.util.Map;

/** Everything a web / Android / iOS client needs to connect to the live chat. */
public record SupportClientConfigResponse(
        @Schema(description = "Native WebSocket STOMP endpoint (Android, iOS, modern browsers), relative to the host",
                example = "/api/ws") String webSocketPath,
        @Schema(description = "SockJS fallback endpoint for browsers / proxies without WebSocket support",
                example = "/api/ws-sockjs") String sockJsPath,
        @Schema(description = "STOMP CONNECT header carrying the access token", example = "Authorization")
        String authHeader,
        @Schema(description = "Destinations to subscribe to (user queues are per signed-in user)")
        Map<String, String> subscriptions,
        @Schema(description = "Destinations to send to; {conversationId} is the conversation id")
        Map<String, String> sendDestinations,
        boolean botEnabled,
        String botName,
        List<SupportCategory> categories,
        long heartbeatMillis) {
}

