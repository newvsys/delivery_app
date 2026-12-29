package com.delivery.support.controller;

import com.delivery.config.OpenApiConfig;
import com.delivery.support.dto.AgentStatusRequest;
import com.delivery.support.dto.MarkReadRequest;
import com.delivery.support.dto.SendMessageRequest;
import com.delivery.support.dto.SupportAgentResponse;
import com.delivery.support.dto.SupportConversationDetailResponse;
import com.delivery.support.dto.SupportConversationResponse;
import com.delivery.support.dto.SupportMessageResponse;
import com.delivery.support.dto.TransferConversationRequest;
import com.delivery.support.model.ConversationStatus;
import com.delivery.support.model.SupportCategory;
import com.delivery.support.service.SupportAgentService;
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
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Agent desk for human support agents (role SUPPORT_AGENT; administrators can act as agents too). Works from the
 * web console and the mobile apps; live updates arrive on {@code /user/queue/support} and {@code /topic/support.desk}.
 */
@RestController
@RequestMapping("/v1/support/agent")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('SUPPORT_AGENT', 'ADMIN')")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
@Tag(name = "Support agent desk", description = "Queue, assignment and replies of human support agents")
public class SupportAgentController {

    private final SupportAgentService agentService;

    @Operation(summary = "My agent profile (created on first use, OFFLINE)")
    @GetMapping("/me")
    public SupportAgentResponse me(@AuthenticationPrincipal Jwt jwt) {
        return agentService.me(userId(jwt));
    }

    @Operation(summary = "Go ONLINE / AWAY / OFFLINE and set the number of parallel chats",
            description = "Going ONLINE assigns waiting chats right away (up to maxConcurrentChats).")
    @PutMapping("/me/status")
    public SupportAgentResponse status(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody AgentStatusRequest request) {
        return agentService.updateStatus(userId(jwt), request);
    }

    @Operation(summary = "All support agents with availability and load (e.g. to pick a transfer target)")
    @GetMapping("/agents")
    public List<SupportAgentResponse> agents() {
        return agentService.agents();
    }

    @Operation(summary = "Conversations: MINE (default), QUEUE (waiting, longest first) or ALL")
    @GetMapping("/conversations")
    public PageResponse<SupportConversationResponse> conversations(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) SupportAgentService.Scope scope,
            @RequestParam(required = false) ConversationStatus status,
            @RequestParam(required = false) SupportCategory category,
            @RequestParam(required = false) UUID requesterId,
            @PageableDefault(size = 20, sort = "lastMessageAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return agentService.conversations(userId(jwt), scope, status, category, requesterId, pageable);
    }

    @Operation(summary = "A conversation with its newest messages")
    @GetMapping("/conversations/{conversationId}")
    public SupportConversationDetailResponse conversation(@PathVariable UUID conversationId,
                                                          @RequestParam(required = false) Integer limit) {
        return agentService.get(conversationId, limit);
    }

    @Operation(summary = "Messages of a conversation (afterId / beforeId cursors, limit 1-100)")
    @GetMapping("/conversations/{conversationId}/messages")
    public List<SupportMessageResponse> messages(@PathVariable UUID conversationId,
                                                 @RequestParam(required = false) Long afterId,
                                                 @RequestParam(required = false) Long beforeId,
                                                 @RequestParam(required = false) Integer limit) {
        return agentService.messages(conversationId, afterId, beforeId, limit);
    }

    @Operation(summary = "Claim a waiting conversation (or take over from the chatbot)")
    @PostMapping("/conversations/{conversationId}/claim")
    public SupportConversationResponse claim(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID conversationId) {
        return agentService.claim(userId(jwt), conversationId);
    }

    @Operation(summary = "Reply to the user (claims unassigned conversations automatically)")
    @PostMapping("/conversations/{conversationId}/messages")
    @ResponseStatus(HttpStatus.CREATED)
    public SupportConversationDetailResponse send(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID conversationId,
                                                  @Valid @RequestBody SendMessageRequest request) {
        return agentService.send(userId(jwt), conversationId, request);
    }

    @Operation(summary = "Mark the user's messages as read")
    @PostMapping("/conversations/{conversationId}/read")
    public SupportConversationResponse read(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID conversationId,
                                            @RequestBody(required = false) MarkReadRequest request) {
        return agentService.markRead(userId(jwt), conversationId, request);
    }

    @Operation(summary = "Transfer the conversation to another agent")
    @PostMapping("/conversations/{conversationId}/transfer")
    public SupportConversationResponse transfer(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID conversationId,
                                                @Valid @RequestBody TransferConversationRequest request) {
        return agentService.transfer(userId(jwt), conversationId, request);
    }

    @Operation(summary = "Put the conversation back into the queue")
    @PostMapping("/conversations/{conversationId}/release")
    public SupportConversationResponse release(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID conversationId) {
        return agentService.release(userId(jwt), conversationId);
    }

    @Operation(summary = "Mark the conversation as resolved (the user can still reply or rate it)")
    @PostMapping("/conversations/{conversationId}/resolve")
    public SupportConversationResponse resolve(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID conversationId) {
        return agentService.resolve(userId(jwt), conversationId);
    }

    @Operation(summary = "Close the conversation for good (spam / duplicate)")
    @PostMapping("/conversations/{conversationId}/close")
    public SupportConversationResponse close(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID conversationId) {
        return agentService.close(userId(jwt), conversationId);
    }

    private static UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}

