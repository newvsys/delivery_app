package com.delivery.support.service;

import com.delivery.common.exception.ApiException;
import com.delivery.common.exception.ErrorCode;
import com.delivery.config.SupportChatProperties;
import com.delivery.storage.model.FilePurpose;
import com.delivery.storage.model.StoredFile;
import com.delivery.storage.service.FileStorageService;
import com.delivery.support.bot.BotContext;
import com.delivery.support.bot.BotReply;
import com.delivery.support.bot.ChatbotEngine;
import com.delivery.support.bot.OrderSnapshot;
import com.delivery.support.bot.SupportOrderLookup;
import com.delivery.support.dto.SupportConversationResponse;
import com.delivery.support.dto.SupportMessageResponse;
import com.delivery.support.dto.SupportRealtimeEvent;
import com.delivery.support.model.AgentAvailability;
import com.delivery.support.model.ClosedBy;
import com.delivery.support.model.ConversationStatus;
import com.delivery.support.model.QuickReply;
import com.delivery.support.model.SenderType;
import com.delivery.support.model.SupportAgent;
import com.delivery.support.model.SupportConversation;
import com.delivery.support.model.SupportMessage;
import com.delivery.support.realtime.SupportNotifier;
import com.delivery.support.repository.SupportAgentRepository;
import com.delivery.support.repository.SupportConversationRepository;
import com.delivery.support.repository.SupportMessageRepository;
import com.delivery.user.model.Role;
import com.delivery.user.model.User;
import com.delivery.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Shared support chat mechanics used by the requester and agent services: appending messages (with unread
 * counters, read pointers, STOMP events and offline pushes), chatbot turns, hand-over to the agent queue,
 * load-balanced agent assignment, resolving and closing.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SupportCore {

    /** Messages that are unread for the requester / for the agent. */
    static final Set<SenderType> REQUESTER_INBOUND = EnumSet.of(SenderType.BOT, SenderType.AGENT, SenderType.SYSTEM);
    static final Set<SenderType> AGENT_INBOUND = EnumSet.of(SenderType.USER);

    static final int DEFAULT_PAGE = 50;
    static final int MAX_PAGE = 100;
    private static final int PREVIEW_LENGTH = 200;
    private static final int DRAIN_BATCH = 50;

    private final SupportConversationRepository conversationRepository;
    private final SupportMessageRepository messageRepository;
    private final SupportAgentRepository agentRepository;
    private final UserRepository userRepository;
    private final SupportViews views;
    private final SupportNotifier notifier;
    private final SupportChatProperties properties;
    private final ChatbotEngine chatbot;
    private final SupportOrderLookup orderLookup;
    private final FileStorageService fileStorageService;

    // ---------------------------------------------------------------- loading

    @Transactional(propagation = Propagation.MANDATORY)
    public SupportConversation lock(UUID conversationId) {
        return conversationRepository.findByIdForUpdate(conversationId)
                .orElseThrow(() -> new ApiException(ErrorCode.SUPPORT_CONVERSATION_NOT_FOUND));
    }

    public SupportConversation load(UUID conversationId) {
        return conversationRepository.findById(conversationId)
                .orElseThrow(() -> new ApiException(ErrorCode.SUPPORT_CONVERSATION_NOT_FOUND));
    }

    public User loadUser(UUID userId) {
        return userRepository.findById(userId).orElseThrow(() -> new ApiException(ErrorCode.USER_NOT_FOUND));
    }

    public static boolean isAgentUser(User user) {
        return user != null && user.isActive() && (user.getRole() == Role.SUPPORT_AGENT || user.getRole() == Role.ADMIN);
    }

    // ---------------------------------------------------------------- messages

    /**
     * Stores a message, updates counters / read pointers / preview and emits {@code MESSAGE_CREATED} to the
     * requester and the assigned agent.
     *
     * @param pushOffline also send an FCM push to the receiving side when it has no live WebSocket
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public SupportMessage append(SupportConversation c, SenderType type, User sender, String senderName, String body,
                                 StoredFile attachment, List<QuickReply> quickReplies, String clientMessageId,
                                 boolean pushOffline) {
        SupportMessage m = new SupportMessage();
        m.setConversation(c);
        m.setSenderType(type);
        m.setSender(sender);
        m.setSenderName(truncate(senderName, 100));
        m.setBody(body);
        m.setAttachment(attachment);
        m.setQuickReplies(quickReplies == null ? new ArrayList<>() : new ArrayList<>(quickReplies));
        m.setClientMessageId(clientMessageId);
        m = messageRepository.saveAndFlush(m);

        Instant now = m.getCreatedAt() != null ? m.getCreatedAt() : Instant.now();
        String preview = preview(body, attachment);
        c.setLastMessageId(m.getId());
        c.setLastMessageAt(now);
        c.setLastMessagePreview(preview);
        switch (type) {
            case USER -> {
                c.setAgentUnreadCount(c.getAgentUnreadCount() + 1);
                c.setRequesterUnreadCount(0);
                c.setRequesterLastReadMessageId(m.getId());
            }
            case AGENT -> {
                c.setRequesterUnreadCount(c.getRequesterUnreadCount() + 1);
                c.setAgentUnreadCount(0);
                c.setAgentLastReadMessageId(m.getId());
                if (c.getFirstAgentResponseAt() == null) {
                    c.setFirstAgentResponseAt(now);
                }
            }
            case BOT, SYSTEM -> c.setRequesterUnreadCount(c.getRequesterUnreadCount() + 1);
        }

        SupportMessageResponse view = views.message(m);
        UUID requesterId = c.getRequester().getId();
        UUID agentId = c.getAssignedAgent() == null ? null : c.getAssignedAgent().getId();
        notifier.toUser(requesterId, SupportRealtimeEvent.MESSAGE_CREATED, c.getId(), view);
        if (agentId != null && !agentId.equals(requesterId)) {
            notifier.toUser(agentId, SupportRealtimeEvent.MESSAGE_CREATED, c.getId(), view);
        }
        if (pushOffline) {
            if (type == SenderType.USER) {
                notifier.pushIfOffline(agentId, c.getId(), "New message from " + c.getRequester().getFullName(),
                        preview);
            } else {
                notifier.pushIfOffline(requesterId, c.getId(),
                        type == SenderType.AGENT ? senderName + " (Support)" : "Support chat", preview);
            }
        }
        return m;
    }

    /** Emits the current conversation state to the requester, the assigned agent, extra agents and the agent desk. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void publish(SupportConversation c, UUID... alsoNotifyAgents) {
        UUID requesterId = c.getRequester().getId();
        notifier.toUser(requesterId, SupportRealtimeEvent.CONVERSATION_UPDATED, c.getId(), views.forRequester(c));
        SupportConversationResponse agentView = views.forAgent(c);
        Set<UUID> agents = new LinkedHashSet<>();
        if (c.getAssignedAgent() != null) {
            agents.add(c.getAssignedAgent().getId());
        }
        if (alsoNotifyAgents != null) {
            Collections.addAll(agents, alsoNotifyAgents);
        }
        agents.remove(null);
        agents.remove(requesterId);
        agents.forEach(id -> notifier.toUser(id, SupportRealtimeEvent.CONVERSATION_UPDATED, c.getId(), agentView));
        notifier.toDesk(SupportRealtimeEvent.CONVERSATION_UPDATED, c.getId(), agentView);
    }

    /** Messages of a conversation: after {@code afterId} (oldest first) or the newest page before {@code beforeId}. */
    public List<SupportMessageResponse> page(UUID conversationId, Long afterId, Long beforeId, Integer limit) {
        int size = limit == null ? DEFAULT_PAGE : Math.max(1, Math.min(limit, MAX_PAGE));
        List<SupportMessage> messages;
        if (afterId != null) {
            messages = messageRepository.findAfter(conversationId, afterId, PageRequest.of(0, size));
        } else {
            messages = new ArrayList<>(messageRepository.findBefore(conversationId,
                    beforeId == null ? Long.MAX_VALUE : beforeId, PageRequest.of(0, size)));
            Collections.reverse(messages);
        }
        return messages.stream().map(views::message).toList();
    }

    public List<SupportMessageResponse> messagesAfter(UUID conversationId, long afterId) {
        return page(conversationId, afterId, null, MAX_PAGE);
    }

    /** Claims an uploaded CHAT_ATTACHMENT of the sender (null when no file is referenced). */
    @Transactional(propagation = Propagation.MANDATORY)
    public StoredFile claimAttachment(UUID fileId, UUID userId) {
        return fileId == null ? null : fileStorageService.claimForUser(fileId, FilePurpose.CHAT_ATTACHMENT, userId);
    }

    /** Label of a quick reply offered in one of the latest bot messages (shown as the user's message text). */
    public String quickReplyLabel(UUID conversationId, String payload) {
        return messageRepository.findBefore(conversationId, Long.MAX_VALUE, PageRequest.of(0, 10)).stream()
                .filter(m -> m.getSenderType() == SenderType.BOT && m.getQuickReplies() != null)
                .flatMap(m -> m.getQuickReplies().stream())
                .filter(q -> payload.equalsIgnoreCase(q.payload()))
                .map(QuickReply::label)
                .findFirst()
                .orElse(payload);
    }

    /** Moves the read pointer of one side forward and tells the other side ("seen"). */
    @Transactional(propagation = Propagation.MANDATORY)
    public void markRead(SupportConversation c, boolean agentSide, UUID readerId, Long lastReadMessageId) {
        long target = lastReadMessageId == null ? c.getLastMessageId()
                : Math.min(lastReadMessageId, c.getLastMessageId());
        long current = agentSide ? c.getAgentLastReadMessageId() : c.getRequesterLastReadMessageId();
        if (target <= current) {
            return;
        }
        if (agentSide) {
            c.setAgentLastReadMessageId(target);
            c.setAgentUnreadCount((int) messageRepository.countByConversationIdAndIdGreaterThanAndSenderTypeIn(
                    c.getId(), target, AGENT_INBOUND));
            notifier.toUser(c.getRequester().getId(), SupportRealtimeEvent.READ, c.getId(),
                    new SupportRealtimeEvent.Read(readerId, true, target));
        } else {
            c.setRequesterLastReadMessageId(target);
            c.setRequesterUnreadCount((int) messageRepository.countByConversationIdAndIdGreaterThanAndSenderTypeIn(
                    c.getId(), target, REQUESTER_INBOUND));
            if (c.getAssignedAgent() != null) {
                notifier.toUser(c.getAssignedAgent().getId(), SupportRealtimeEvent.READ, c.getId(),
                        new SupportRealtimeEvent.Read(readerId, false, target));
            }
        }
        publish(c);
    }

    /** Forwards a typing indicator to the other side (not persisted). */
    @Transactional(readOnly = true)
    public void typing(UUID userId, UUID conversationId, boolean typing) {
        SupportConversation c = load(conversationId);
        if (c.getStatus().isClosed()) {
            return;
        }
        if (c.isRequester(userId)) {
            if (c.getAssignedAgent() != null && c.getStatus() == ConversationStatus.ASSIGNED) {
                notifier.toUserNow(c.getAssignedAgent().getId(), SupportRealtimeEvent.TYPING, c.getId(),
                        new SupportRealtimeEvent.Typing(userId, c.getRequester().getFullName(), false, typing));
            }
            return;
        }
        User user = loadUser(userId);
        if (!isAgentUser(user)) {
            throw new ApiException(ErrorCode.SUPPORT_CONVERSATION_NOT_FOUND);
        }
        if (c.isAssignedTo(userId)) {
            notifier.toUserNow(c.getRequester().getId(), SupportRealtimeEvent.TYPING, c.getId(),
                    new SupportRealtimeEvent.Typing(null, SupportViews.firstName(user.getFullName()), true, typing));
        }
    }

    // ---------------------------------------------------------------- chatbot

    @Transactional(propagation = Propagation.MANDATORY)
    public void greet(SupportConversation c) {
        botMessage(c, chatbot.greet(context(c, null, null)));
    }

    /** Lets the chatbot answer the user's message and performs the hand-over / resolve it asks for. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void botTurn(SupportConversation c, String text, String payload) {
        BotReply reply;
        try {
            reply = chatbot.reply(context(c, text, payload));
        } catch (RuntimeException ex) {
            log.error("Chatbot failed for conversationId={}; handing over to an agent", c.getId(), ex);
            reply = BotReply.handoff("Let me connect you to a support agent.");
        }
        c.setBotFallbackCount(reply.understood() ? 0 : c.getBotFallbackCount() + 1);
        botMessage(c, reply);
        switch (reply.action()) {
            case HANDOFF -> handoff(c);
            case RESOLVE -> resolve(c, null);
            case NONE -> {
                // keep chatting with the bot
            }
        }
    }

    private void botMessage(SupportConversation c, BotReply reply) {
        if (reply.text() != null && !reply.text().isBlank()) {
            append(c, SenderType.BOT, null, properties.botName(), reply.text(), null, reply.quickReplies(), null, false);
        }
    }

    private BotContext context(SupportConversation c, String text, String payload) {
        UUID userId = c.getRequester().getId();
        Supplier<Optional<OrderSnapshot>> order = memoize(() -> c.getOrderId() != null && c.getOrderNumber() != null
                ? orderLookup.find(userId, c.getOrderType(), c.getOrderId())
                : orderLookup.latest(userId));
        return new BotContext(userId, c.getRequesterRole(), c.getRequester().getFullName(), text, payload,
                c.getCategory(), order, c.getBotFallbackCount());
    }

    // ---------------------------------------------------------------- hand-over and assignment

    /** Queues the conversation for a human agent and assigns one right away if an agent has a free slot. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void handoff(SupportConversation c) {
        if (c.getStatus() == ConversationStatus.WAITING_FOR_AGENT || c.getStatus() == ConversationStatus.ASSIGNED
                || c.getStatus().isClosed()) {
            return;
        }
        c.setStatus(ConversationStatus.WAITING_FOR_AGENT);
        c.setAssignedAgent(null);
        c.setResolvedAt(null);
        c.setHandoffRequestedAt(Instant.now());
        c.setBotFallbackCount(0);
        if (!tryAutoAssign(c, Set.of())) {
            append(c, SenderType.SYSTEM, null, null, "All our support agents are busy right now. You're in the queue "
                    + "and an agent will join shortly - you'll be notified when they reply.", null, List.of(), null, false);
            notifier.pushToRole(Role.SUPPORT_AGENT, c.getId(), "New support chat waiting",
                    c.getRequester().getFullName() + ": " + Objects.toString(c.getLastMessagePreview(), ""));
        }
    }

    /** Assigns the least loaded ONLINE agent with a free slot (excluding {@code excluded}); false if none. */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean tryAutoAssign(SupportConversation c, Set<UUID> excluded) {
        Optional<User> agent = pickAgent(excluded);
        agent.ifPresent(a -> assign(c, a));
        return agent.isPresent();
    }

    private Optional<User> pickAgent(Set<UUID> excluded) {
        List<SupportAgent> online = agentRepository.findByAvailability(AgentAvailability.ONLINE).stream()
                .filter(a -> !excluded.contains(a.getUserId()))
                .toList();
        if (online.isEmpty()) {
            return Optional.empty();
        }
        Map<UUID, Long> load = activeChats(online.stream().map(SupportAgent::getUserId).toList());
        return online.stream()
                .filter(a -> load.getOrDefault(a.getUserId(), 0L) < a.getMaxConcurrentChats())
                .sorted(Comparator.<SupportAgent>comparingLong(a -> load.getOrDefault(a.getUserId(), 0L))
                        .thenComparing(SupportAgent::getLastAssignedAt,
                                Comparator.nullsFirst(Comparator.naturalOrder())))
                .map(a -> userRepository.findById(a.getUserId()).filter(SupportCore::isAgentUser))
                .flatMap(Optional::stream)
                .findFirst();
    }

    public Map<UUID, Long> activeChats(Collection<UUID> agentIds) {
        Map<UUID, Long> load = new HashMap<>();
        if (agentIds.isEmpty()) {
            return load;
        }
        for (Object[] row : conversationRepository.countActiveByAgent(agentIds)) {
            load.put((UUID) row[0], ((Number) row[1]).longValue());
        }
        return load;
    }

    /** Assigns (or re-assigns) the conversation to the agent and announces it in the chat. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void assign(SupportConversation c, User agent) {
        Instant now = Instant.now();
        c.setAssignedAgent(agent);
        c.setStatus(ConversationStatus.ASSIGNED);
        c.setAssignedAt(now);
        c.setResolvedAt(null);
        if (c.getHandoffRequestedAt() == null) {
            c.setHandoffRequestedAt(now);
        }
        c.setAgentUnreadCount((int) messageRepository.countByConversationIdAndIdGreaterThanAndSenderTypeIn(
                c.getId(), c.getAgentLastReadMessageId(), AGENT_INBOUND));
        ensureProfile(agent).setLastAssignedAt(now);
        append(c, SenderType.SYSTEM, null, null, SupportViews.firstName(agent.getFullName())
                + " from our support team has joined the chat.", null, List.of(), null, true);
        notifier.pushIfOffline(agent.getId(), c.getId(), "Support chat assigned to you",
                c.getRequester().getFullName() + ": " + Objects.toString(c.getSubject(), c.getCategory().name()));
        log.info("Support conversation assigned: conversationId={} agentId={}", c.getId(), agent.getId());
    }

    /** Assigns waiting conversations (longest waiting first) while ONLINE agents have free slots. */
    @Transactional
    public void drainQueue() {
        if (agentRepository.countByAvailability(AgentAvailability.ONLINE) == 0) {
            return;
        }
        for (UUID id : conversationRepository.findWaitingIds(PageRequest.of(0, DRAIN_BATCH))) {
            SupportConversation c = lock(id);
            if (c.getStatus() != ConversationStatus.WAITING_FOR_AGENT) {
                continue;
            }
            if (!tryAutoAssign(c, Set.of())) {
                break;
            }
            publish(c);
        }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public SupportAgent ensureProfile(User user) {
        return agentRepository.findById(user.getId()).orElseGet(() -> {
            SupportAgent agent = new SupportAgent();
            agent.setUserId(user.getId());
            agent.setDisplayName(truncate(user.getFullName(), 100));
            agent.setAvailability(AgentAvailability.OFFLINE);
            agent.setMaxConcurrentChats(properties.defaultMaxConcurrentChats());
            return agentRepository.save(agent);
        });
    }

    // ---------------------------------------------------------------- resolve / close

    /** Marks the issue as solved; the requester can still reply (reopens) or rate the chat. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void resolve(SupportConversation c, User agent) {
        c.setStatus(ConversationStatus.RESOLVED);
        c.setResolvedAt(Instant.now());
        if (agent != null) {
            append(c, SenderType.SYSTEM, null, null, SupportViews.firstName(agent.getFullName())
                    + " marked this chat as resolved. Reply here if you need more help, or rate this chat.",
                    null, List.of(), null, true);
        }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void close(SupportConversation c, ClosedBy closedBy, String note) {
        c.setStatus(ConversationStatus.CLOSED);
        c.setClosedAt(Instant.now());
        c.setClosedBy(closedBy);
        if (note != null) {
            append(c, SenderType.SYSTEM, null, null, note, null, List.of(), null, false);
        }
        log.info("Support conversation closed: conversationId={} by={}", c.getId(), closedBy);
    }

    /** Closes one idle BOT / RESOLVED conversation (used by the auto-close job). */
    @Transactional
    public boolean closeIdle(UUID conversationId, Instant idleBefore) {
        SupportConversation c = lock(conversationId);
        if ((c.getStatus() != ConversationStatus.BOT && c.getStatus() != ConversationStatus.RESOLVED)
                || !c.getLastMessageAt().isBefore(idleBefore)) {
            return false;
        }
        close(c, ClosedBy.SYSTEM, "This chat was closed due to inactivity. Start a new chat any time you need help.");
        publish(c);
        return true;
    }

    // ---------------------------------------------------------------- helpers

    static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.strip();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String preview(String body, StoredFile attachment) {
        String text = body == null ? "" : body.strip().replaceAll("\\s+", " ");
        if (attachment != null) {
            text = text.isEmpty() ? "[Attachment]" : "[Attachment] " + text;
        }
        return truncate(text, PREVIEW_LENGTH);
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max - 3) + "...";
    }

    private static <T> Supplier<T> memoize(Supplier<T> delegate) {
        return new Supplier<>() {
            private boolean loaded;
            private T value;

            @Override
            public T get() {
                if (!loaded) {
                    value = delegate.get();
                    loaded = true;
                }
                return value;
            }
        };
    }
}


