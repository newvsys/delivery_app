package com.delivery.support.controller;

import com.delivery.common.exception.ApiException;
import com.delivery.common.exception.ErrorCode;
import com.delivery.support.dto.MarkReadRequest;
import com.delivery.support.dto.SendMessageRequest;
import com.delivery.support.dto.TypingRequest;
import com.delivery.support.realtime.SupportNotifier;
import com.delivery.support.service.SupportAgentService;
import com.delivery.support.service.SupportChatService;
import com.delivery.support.service.SupportCore;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.MessageExceptionHandler;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.annotation.SendToUser;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Controller;

import java.security.Principal;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * STOMP (WebSocket) entry points of the live chat - the low-latency alternative to the REST endpoints used by the
 * web, Android and iOS apps. Results arrive as events on {@code /user/queue/support}; failures on
 * {@code /user/queue/errors} as {@code {code, message, receiptId}}.
 */
@Slf4j
@Controller
@RequiredArgsConstructor
public class SupportStompController {

    private static final Set<String> AGENT_AUTHORITIES = Set.of("ROLE_SUPPORT_AGENT", "ROLE_ADMIN");

    private final SupportChatService chatService;
    private final SupportAgentService agentService;
    private final SupportCore core;
    private final Validator validator;

    // ---------------------------------------------------------------- requester

    @MessageMapping("/support.conversations.{conversationId}.send")
    public void send(@DestinationVariable UUID conversationId, @Payload SendMessageRequest request, Principal principal) {
        validate(request);
        chatService.send(userId(principal), conversationId, request);
    }

    @MessageMapping("/support.conversations.{conversationId}.read")
    public void read(@DestinationVariable UUID conversationId, @Payload(required = false) MarkReadRequest request,
                     Principal principal) {
        chatService.markRead(userId(principal), conversationId, request);
    }

    /** Typing indicator of either side (requester or assigned agent). */
    @MessageMapping("/support.conversations.{conversationId}.typing")
    public void typing(@DestinationVariable UUID conversationId, @Payload TypingRequest request, Principal principal) {
        core.typing(userId(principal), conversationId, request != null && request.typing());
    }

    // ---------------------------------------------------------------- agent

    @MessageMapping("/support.agent.conversations.{conversationId}.send")
    public void agentSend(@DestinationVariable UUID conversationId, @Payload SendMessageRequest request,
                          Principal principal) {
        requireAgent(principal);
        validate(request);
        agentService.send(userId(principal), conversationId, request);
    }

    @MessageMapping("/support.agent.conversations.{conversationId}.read")
    public void agentRead(@DestinationVariable UUID conversationId, @Payload(required = false) MarkReadRequest request,
                          Principal principal) {
        requireAgent(principal);
        agentService.markRead(userId(principal), conversationId, request);
    }

    // ---------------------------------------------------------------- errors

    @MessageExceptionHandler(ApiException.class)
    @SendToUser(destinations = SupportNotifier.ERROR_QUEUE, broadcast = false)
    public Map<String, Object> handleApi(ApiException ex, @Header(name = "receipt", required = false) String receipt) {
        return error(ex.getErrorCode().name(), ex.getMessage(), receipt);
    }

    @MessageExceptionHandler(AccessDeniedException.class)
    @SendToUser(destinations = SupportNotifier.ERROR_QUEUE, broadcast = false)
    public Map<String, Object> handleDenied(AccessDeniedException ex,
                                            @Header(name = "receipt", required = false) String receipt) {
        return error(ErrorCode.ACCESS_DENIED.name(), ErrorCode.ACCESS_DENIED.getDefaultMessage(), receipt);
    }

    @MessageExceptionHandler(Exception.class)
    @SendToUser(destinations = SupportNotifier.ERROR_QUEUE, broadcast = false)
    public Map<String, Object> handleOther(Exception ex, @Header(name = "receipt", required = false) String receipt) {
        log.warn("STOMP support chat message failed: {}", ex.toString());
        return error(ErrorCode.MALFORMED_REQUEST.name(), "The message could not be processed.", receipt);
    }

    // ---------------------------------------------------------------- helpers

    private void validate(SendMessageRequest request) {
        if (request == null) {
            throw new ApiException(ErrorCode.MALFORMED_REQUEST);
        }
        Set<ConstraintViolation<SendMessageRequest>> violations = validator.validate(request);
        if (!violations.isEmpty()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, violations.stream()
                    .map(v -> v.getPropertyPath() + " " + v.getMessage())
                    .sorted()
                    .collect(Collectors.joining("; ")));
        }
    }

    private static void requireAgent(Principal principal) {
        boolean agent = principal instanceof Authentication auth && auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority).anyMatch(AGENT_AUTHORITIES::contains);
        if (!agent) {
            throw new AccessDeniedException("Support agents only.");
        }
    }

    private static UUID userId(Principal principal) {
        if (principal == null) {
            throw new AccessDeniedException("Not authenticated.");
        }
        return UUID.fromString(principal.getName());
    }

    private static Map<String, Object> error(String code, String message, String receipt) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", code);
        body.put("message", message);
        body.put("receiptId", receipt);
        body.put("at", Instant.now());
        return body;
    }
}

