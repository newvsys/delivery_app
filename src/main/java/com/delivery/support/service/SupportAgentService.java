package com.delivery.support.service;

import com.delivery.common.exception.ApiException;
import com.delivery.common.exception.ErrorCode;
import com.delivery.storage.model.StoredFile;
import com.delivery.support.dto.AgentStatusRequest;
import com.delivery.support.dto.MarkReadRequest;
import com.delivery.support.dto.SendMessageRequest;
import com.delivery.support.dto.SupportAgentResponse;
import com.delivery.support.dto.SupportConversationDetailResponse;
import com.delivery.support.dto.SupportConversationResponse;
import com.delivery.support.dto.SupportMessageResponse;
import com.delivery.support.dto.SupportStatsResponse;
import com.delivery.support.dto.TransferConversationRequest;
import com.delivery.support.model.AgentAvailability;
import com.delivery.support.model.ClosedBy;
import com.delivery.support.model.ConversationStatus;
import com.delivery.support.model.SenderType;
import com.delivery.support.model.SupportAgent;
import com.delivery.support.model.SupportCategory;
import com.delivery.support.model.SupportConversation;
import com.delivery.support.realtime.SupportNotifier;
import com.delivery.support.repository.SupportAgentRepository;
import com.delivery.support.repository.SupportConversationRepository;
import com.delivery.support.repository.SupportMessageRepository;
import com.delivery.user.dto.PageResponse;
import com.delivery.user.model.Role;
import com.delivery.user.model.User;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Agent desk for users with role SUPPORT_AGENT (and ADMIN): availability, queue, claiming, replying, transferring,
 * releasing, resolving and closing conversations, plus dashboard statistics.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SupportAgentService {

    /** Which conversations an agent lists. */
    public enum Scope {
        /** Assigned to the calling agent. */
        MINE,
        /** Waiting for an agent (longest waiting first). */
        QUEUE,
        /** Everything, e.g. for supervisors. */
        ALL
    }

    private final SupportCore core;
    private final SupportConversationRepository conversationRepository;
    private final SupportMessageRepository messageRepository;
    private final SupportAgentRepository agentRepository;
    private final SupportViews views;
    private final SupportNotifier notifier;

    // ---------------------------------------------------------------- agent profile

    @Transactional
    public SupportAgentResponse me(UUID agentId) {
        SupportAgent profile = core.ensureProfile(agentUser(agentId));
        profile.setLastSeenAt(Instant.now());
        return view(profile, core.activeChats(List.of(agentId)).getOrDefault(agentId, 0L));
    }

    /** Going ONLINE immediately pulls waiting conversations from the queue (up to the free slots). */
    @Transactional
    public SupportAgentResponse updateStatus(UUID agentId, AgentStatusRequest request) {
        SupportAgent profile = core.ensureProfile(agentUser(agentId));
        profile.setAvailability(request.availability());
        if (request.maxConcurrentChats() != null) {
            profile.setMaxConcurrentChats(request.maxConcurrentChats());
        }
        profile.setLastSeenAt(Instant.now());
        agentRepository.flush();
        log.info("Support agent availability: agentId={} {} max={}", agentId, profile.getAvailability(),
                profile.getMaxConcurrentChats());
        if (profile.getAvailability() == AgentAvailability.ONLINE) {
            core.drainQueue();
        }
        return view(profile, core.activeChats(List.of(agentId)).getOrDefault(agentId, 0L));
    }

    @Transactional(readOnly = true)
    public List<SupportAgentResponse> agents() {
        List<SupportAgent> agents = agentRepository.findAllByOrderByDisplayNameAsc();
        Map<UUID, Long> load = core.activeChats(agents.stream().map(SupportAgent::getUserId).toList());
        return agents.stream().map(a -> view(a, load.getOrDefault(a.getUserId(), 0L))).toList();
    }

    // ---------------------------------------------------------------- conversations

    @Transactional(readOnly = true)
    public PageResponse<SupportConversationResponse> conversations(UUID agentId, Scope scope, ConversationStatus status,
                                                                   SupportCategory category, UUID requesterId,
                                                                   Pageable pageable) {
        Scope effective = scope == null ? Scope.MINE : scope;
        Specification<SupportConversation> spec = (root, query, cb) -> cb.conjunction();
        switch (effective) {
            case MINE -> spec = spec.and((root, query, cb) -> cb.equal(root.get("assignedAgent").get("id"), agentId));
            case QUEUE -> {
                spec = spec.and((root, query, cb) ->
                        cb.equal(root.get("status"), ConversationStatus.WAITING_FOR_AGENT));
                pageable = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                        Sort.by(Sort.Direction.ASC, "handoffRequestedAt"));
            }
            case ALL -> {
                // no restriction
            }
        }
        if (status != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), status));
        }
        if (category != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("category"), category));
        }
        if (requesterId != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("requester").get("id"), requesterId));
        }
        return PageResponse.from(conversationRepository.findAll(spec, pageable).map(views::forAgent));
    }

    @Transactional(readOnly = true)
    public SupportConversationDetailResponse get(UUID conversationId, Integer limit) {
        SupportConversation c = core.load(conversationId);
        return new SupportConversationDetailResponse(views.forAgent(c), core.page(c.getId(), null, null, limit));
    }

    @Transactional(readOnly = true)
    public List<SupportMessageResponse> messages(UUID conversationId, Long afterId, Long beforeId, Integer limit) {
        return core.page(core.load(conversationId).getId(), afterId, beforeId, limit);
    }

    /** Takes a waiting (or bot / resolved) conversation. */
    @Transactional
    public SupportConversationResponse claim(UUID agentId, UUID conversationId) {
        User agent = agentUser(agentId);
        SupportConversation c = core.lock(conversationId);
        requireOpen(c);
        if (c.getStatus() == ConversationStatus.ASSIGNED) {
            if (c.isAssignedTo(agentId)) {
                return views.forAgent(c);
            }
            throw new ApiException(ErrorCode.SUPPORT_CONVERSATION_ALREADY_ASSIGNED);
        }
        UUID previous = c.getAssignedAgent() == null ? null : c.getAssignedAgent().getId();
        core.assign(c, agent);
        core.publish(c, previous);
        return views.forAgent(c);
    }

    /**
     * Agent reply. Replying to an unassigned (bot / waiting / resolved) conversation claims it first; replying to a
     * conversation another agent handles is rejected.
     */
    @Transactional
    public SupportConversationDetailResponse send(UUID agentId, UUID conversationId, SendMessageRequest request) {
        User agent = agentUser(agentId);
        SupportConversation c = core.lock(conversationId);
        String clientId = SupportCore.trimToNull(request.clientMessageId());
        if (clientId != null) {
            var existing = messageRepository.findByConversationIdAndClientMessageId(c.getId(), clientId);
            if (existing.isPresent()) {
                return new SupportConversationDetailResponse(views.forAgent(c),
                        core.messagesAfter(c.getId(), existing.get().getId() - 1));
            }
        }
        requireOpen(c);
        String text = SupportCore.trimToNull(request.body());
        if (text == null && request.attachmentFileId() == null) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "body or attachmentFileId is required.");
        }

        long before = c.getLastMessageId();
        if (c.isAssignedTo(agentId)) {
            if (c.getStatus() != ConversationStatus.ASSIGNED) {
                c.setStatus(ConversationStatus.ASSIGNED);
                c.setResolvedAt(null);
            }
        } else if (c.getStatus() == ConversationStatus.ASSIGNED && c.getAssignedAgent() != null) {
            throw new ApiException(ErrorCode.SUPPORT_CONVERSATION_ALREADY_ASSIGNED);
        } else {
            core.assign(c, agent);
        }
        StoredFile attachment = core.claimAttachment(request.attachmentFileId(), agentId);
        core.append(c, SenderType.AGENT, agent, SupportViews.firstName(agent.getFullName()), text, attachment,
                List.of(), clientId, true);
        core.publish(c);
        return new SupportConversationDetailResponse(views.forAgent(c), core.messagesAfter(c.getId(), before));
    }

    @Transactional
    public SupportConversationResponse markRead(UUID agentId, UUID conversationId, MarkReadRequest request) {
        agentUser(agentId);
        SupportConversation c = core.lock(conversationId);
        if (c.isAssignedTo(agentId)) {
            core.markRead(c, true, agentId, request == null ? null : request.lastReadMessageId());
        }
        return views.forAgent(c);
    }

    /** Hands the conversation over to another agent (the current agent or an admin may do so). */
    @Transactional
    public SupportConversationResponse transfer(UUID agentId, UUID conversationId, TransferConversationRequest request) {
        User agent = agentUser(agentId);
        SupportConversation c = core.lock(conversationId);
        requireOpen(c);
        requireHandledBy(c, agent);
        User target = core.loadUser(request.agentUserId());
        if (!SupportCore.isAgentUser(target)) {
            throw new ApiException(ErrorCode.SUPPORT_AGENT_NOT_FOUND);
        }
        if (c.isAssignedTo(target.getId()) && c.getStatus() == ConversationStatus.ASSIGNED) {
            return views.forAgent(c);
        }
        UUID previous = c.getAssignedAgent() == null ? null : c.getAssignedAgent().getId();
        core.assign(c, target);
        String note = SupportCore.trimToNull(request.note());
        if (note != null) {
            notifier.pushIfOffline(target.getId(), c.getId(), "Chat transferred by "
                    + SupportViews.firstName(agent.getFullName()), note);
        }
        core.publish(c, previous);
        log.info("Support conversation transferred: conversationId={} from={} to={} by={}", c.getId(), previous,
                target.getId(), agentId);
        return views.forAgent(c);
    }

    /** Puts the conversation back into the queue; another ONLINE agent with a free slot gets it right away. */
    @Transactional
    public SupportConversationResponse release(UUID agentId, UUID conversationId) {
        User agent = agentUser(agentId);
        SupportConversation c = core.lock(conversationId);
        requireOpen(c);
        requireHandledBy(c, agent);
        UUID previous = c.getAssignedAgent() == null ? null : c.getAssignedAgent().getId();
        c.setAssignedAgent(null);
        c.setStatus(ConversationStatus.WAITING_FOR_AGENT);
        c.setHandoffRequestedAt(Instant.now());
        c.setResolvedAt(null);
        if (!core.tryAutoAssign(c, previous == null ? Set.of() : Set.of(previous))) {
            core.append(c, SenderType.SYSTEM, null, null, "We're connecting you to another support agent. Please "
                    + "stay in this chat.", null, List.of(), null, true);
        }
        core.publish(c, previous);
        return views.forAgent(c);
    }

    @Transactional
    public SupportConversationResponse resolve(UUID agentId, UUID conversationId) {
        User agent = agentUser(agentId);
        SupportConversation c = core.lock(conversationId);
        requireOpen(c);
        if (c.getStatus() == ConversationStatus.RESOLVED) {
            return views.forAgent(c);
        }
        requireHandledBy(c, agent);
        core.resolve(c, agent);
        core.publish(c);
        core.drainQueue();
        return views.forAgent(c);
    }

    /** Closes the conversation for good (e.g. spam / duplicate). */
    @Transactional
    public SupportConversationResponse close(UUID agentId, UUID conversationId) {
        User agent = agentUser(agentId);
        SupportConversation c = core.lock(conversationId);
        if (c.getStatus().isClosed()) {
            return views.forAgent(c);
        }
        requireHandledBy(c, agent);
        core.close(c, ClosedBy.AGENT, "This chat was closed by our support team. Start a new chat any time you "
                + "need help.");
        core.publish(c);
        core.drainQueue();
        return views.forAgent(c);
    }

    // ---------------------------------------------------------------- admin

    @Transactional(readOnly = true)
    public SupportStatsResponse stats() {
        Map<ConversationStatus, Long> byStatus = new EnumMap<>(ConversationStatus.class);
        for (ConversationStatus s : ConversationStatus.values()) {
            byStatus.put(s, 0L);
        }
        for (Object[] row : conversationRepository.countByStatus()) {
            byStatus.put((ConversationStatus) row[0], ((Number) row[1]).longValue());
        }
        Double average = null;
        long rated = 0;
        List<Object[]> rating = conversationRepository.ratingSummary();
        if (!rating.isEmpty() && rating.get(0) != null) {
            Object[] row = rating.get(0);
            average = row[0] == null ? null : Math.round(((Number) row[0]).doubleValue() * 100) / 100.0;
            rated = row[1] == null ? 0 : ((Number) row[1]).longValue();
        }
        return new SupportStatsResponse(byStatus, byStatus.get(ConversationStatus.WAITING_FOR_AGENT),
                agentRepository.countByAvailability(AgentAvailability.ONLINE),
                agentRepository.countByAvailability(AgentAvailability.AWAY), average, rated);
    }

    // ---------------------------------------------------------------- helpers

    private User agentUser(UUID agentId) {
        User user = core.loadUser(agentId);
        if (!SupportCore.isAgentUser(user)) {
            throw new ApiException(ErrorCode.ACCESS_DENIED);
        }
        return user;
    }

    /** Only the assigned agent may act on an assigned conversation; admins may act on any. */
    private static void requireHandledBy(SupportConversation c, User agent) {
        if (agent.getRole() == Role.ADMIN || c.isAssignedTo(agent.getId())) {
            return;
        }
        if (c.getAssignedAgent() != null) {
            throw new ApiException(ErrorCode.SUPPORT_CONVERSATION_ALREADY_ASSIGNED);
        }
        if (c.getStatus() == ConversationStatus.ASSIGNED) {
            throw new ApiException(ErrorCode.SUPPORT_CONVERSATION_STATE_CONFLICT);
        }
    }

    private static void requireOpen(SupportConversation c) {
        if (c.getStatus().isClosed()) {
            throw new ApiException(ErrorCode.SUPPORT_CONVERSATION_CLOSED);
        }
    }

    private static SupportAgentResponse view(SupportAgent a, long activeChats) {
        return new SupportAgentResponse(a.getUserId(), a.getDisplayName(), a.getAvailability(),
                a.getMaxConcurrentChats(), activeChats, a.getLastSeenAt(), a.getLastAssignedAt());
    }
}

