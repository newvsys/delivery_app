package com.delivery.support.controller;

import com.delivery.config.OpenApiConfig;
import com.delivery.config.SupportChatProperties;
import com.delivery.config.WebSocketConfig;
import com.delivery.support.dto.MarkReadRequest;
import com.delivery.support.dto.RateConversationRequest;
import com.delivery.support.dto.SendMessageRequest;
import com.delivery.support.dto.StartConversationRequest;
import com.delivery.support.dto.SupportClientConfigResponse;
import com.delivery.support.dto.SupportConversationDetailResponse;
import com.delivery.support.dto.SupportConversationResponse;
import com.delivery.support.dto.SupportMessageResponse;
import com.delivery.support.model.SupportCategory;
import com.delivery.support.realtime.SupportNotifier;
import com.delivery.support.service.SupportChatService;
import com.delivery.user.dto.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Live support chat for the signed-in user (customer, delivery person / partner, restaurant, store) from the web,
 * Android and iOS apps. The chatbot answers first; "escalate" or the bot itself hands over to a human agent.
 * Real-time updates arrive over STOMP ({@code GET /v1/support/config}); every action is also available over REST
 * so clients can fall back to polling {@code /messages?afterId=}.
 */
@RestController
@RequestMapping("/v1/support")
@RequiredArgsConstructor
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
@Tag(name = "Support chat", description = "Live chat with the chatbot and human support agents (web, Android, iOS)")
public class SupportChatController {

    private final SupportChatService chatService;
    private final SupportChatProperties properties;

    @Operation(summary = "WebSocket / STOMP connection details for the chat clients")
    @GetMapping("/config")
    public SupportClientConfigResponse config() {
        Map<String, String> subscriptions = new LinkedHashMap<>();
        subscriptions.put("events", "/user" + SupportNotifier.USER_QUEUE);
        subscriptions.put("errors", "/user" + SupportNotifier.ERROR_QUEUE);
        subscriptions.put("agentDesk", SupportNotifier.DESK_TOPIC + " (SUPPORT_AGENT / ADMIN only)");
        Map<String, String> send = new LinkedHashMap<>();
        send.put("message", "/app/support.conversations.{conversationId}.send");
        send.put("typing", "/app/support.conversations.{conversationId}.typing");
        send.put("read", "/app/support.conversations.{conversationId}.read");
        send.put("agentMessage", "/app/support.agent.conversations.{conversationId}.send");
        send.put("agentRead", "/app/support.agent.conversations.{conversationId}.read");
        return new SupportClientConfigResponse("/api" + WebSocketConfig.WS_PATH, "/api" + WebSocketConfig.SOCKJS_PATH,
                "Authorization", subscriptions, send, properties.botEnabled(), properties.botName(),
                List.copyOf(Arrays.asList(SupportCategory.values())), WebSocketConfig.HEARTBEAT_MILLIS);
    }

    @Operation(summary = "Start a support chat",
            description = "Optionally linked to one of your orders. The chatbot greets you / answers the first message; "
                    + "requestAgent=true skips the bot and queues the chat for a human agent.")
    @PostMapping("/conversations")
    @ResponseStatus(HttpStatus.CREATED)
    public SupportConversationDetailResponse start(@AuthenticationPrincipal Jwt jwt,
                                                   @Valid @RequestBody StartConversationRequest request) {
        return chatService.start(userId(jwt), request);
    }

    @Operation(summary = "My support chats (newest activity first)")
    @GetMapping("/conversations")
    public PageResponse<SupportConversationResponse> conversations(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "false") boolean activeOnly,
            @PageableDefault(size = 20, sort = "lastMessageAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return chatService.list(userId(jwt), activeOnly, pageable);
    }

    @Operation(summary = "A support chat with its newest messages")
    @GetMapping("/conversations/{conversationId}")
    public SupportConversationDetailResponse conversation(@AuthenticationPrincipal Jwt jwt,
                                                          @PathVariable UUID conversationId,
                                                          @RequestParam(required = false) Integer limit) {
        return chatService.get(userId(jwt), conversationId, limit);
    }

    @Operation(summary = "Messages of a chat",
            description = "afterId: messages newer than this id (oldest first) - use after a reconnect or for polling. "
                    + "beforeId: the page of older messages before this id (for scrolling up). limit: 1-100, default 50.")
    @GetMapping("/conversations/{conversationId}/messages")
    public List<SupportMessageResponse> messages(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID conversationId,
                                                 @RequestParam(required = false) Long afterId,
                                                 @RequestParam(required = false) Long beforeId,
                                                 @RequestParam(required = false) Integer limit) {
        return chatService.messages(userId(jwt), conversationId, afterId, beforeId, limit);
    }

    @Operation(summary = "Send a message (text, attachment and / or chatbot quick reply)",
            description = "Returns your message followed by any chatbot reply. Upload attachments first via "
                    + "POST /v1/uploads?purpose=CHAT_ATTACHMENT. Writing to a RESOLVED chat reopens it.")
    @PostMapping("/conversations/{conversationId}/messages")
    @ResponseStatus(HttpStatus.CREATED)
    public SupportConversationDetailResponse send(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID conversationId,
                                                  @Valid @RequestBody SendMessageRequest request) {
        return chatService.send(userId(jwt), conversationId, request);
    }

    @Operation(summary = "Talk to a human agent", description = "Leaves the chatbot and queues the chat for the next free agent.")
    @PostMapping("/conversations/{conversationId}/escalate")
    public SupportConversationDetailResponse escalate(@AuthenticationPrincipal Jwt jwt,
                                                      @PathVariable UUID conversationId) {
        return chatService.escalate(userId(jwt), conversationId);
    }

    @Operation(summary = "Mark messages as read (read receipt for the agent)")
    @PostMapping("/conversations/{conversationId}/read")
    public SupportConversationResponse read(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID conversationId,
                                            @RequestBody(required = false) MarkReadRequest request) {
        return chatService.markRead(userId(jwt), conversationId, request);
    }

    @Operation(summary = "Close the chat")
    @PostMapping("/conversations/{conversationId}/close")
    public SupportConversationResponse close(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID conversationId) {
        return chatService.close(userId(jwt), conversationId);
    }

    @Operation(summary = "Rate a resolved / closed chat (1-5)")
    @PostMapping("/conversations/{conversationId}/rating")
    public SupportConversationResponse rate(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID conversationId,
                                            @Valid @RequestBody RateConversationRequest request) {
        return chatService.rate(userId(jwt), conversationId, request);
    }

    private static UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}

