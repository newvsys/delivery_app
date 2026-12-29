package com.delivery.support.service;

import com.delivery.common.exception.ApiException;
import com.delivery.common.exception.ErrorCode;
import com.delivery.config.SupportChatProperties;
import com.delivery.order.model.OrderType;
import com.delivery.storage.model.StoredFile;
import com.delivery.support.bot.OrderSnapshot;
import com.delivery.support.bot.SupportOrderLookup;
import com.delivery.support.dto.MarkReadRequest;
import com.delivery.support.dto.RateConversationRequest;
import com.delivery.support.dto.SendMessageRequest;
import com.delivery.support.dto.StartConversationRequest;
import com.delivery.support.dto.SupportConversationDetailResponse;
import com.delivery.support.dto.SupportConversationResponse;
import com.delivery.support.dto.SupportMessageResponse;
import com.delivery.support.model.ChatChannel;
import com.delivery.support.model.ClosedBy;
import com.delivery.support.model.ConversationStatus;
import com.delivery.support.model.SenderType;
import com.delivery.support.model.SupportCategory;
import com.delivery.support.model.SupportConversation;
import com.delivery.support.model.SupportMessage;
import com.delivery.support.repository.SupportConversationRepository;
import com.delivery.support.repository.SupportMessageRepository;
import com.delivery.user.dto.PageResponse;
import com.delivery.user.model.Role;
import com.delivery.user.model.User;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Support chat for the signed-in user (customer, rider, merchant): start a chat, talk to the chatbot, ask for a
 * human agent, read receipts, close and rate. Every user only sees their own conversations.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SupportChatService {

    private final SupportCore core;
    private final SupportConversationRepository conversationRepository;
    private final SupportMessageRepository messageRepository;
    private final SupportViews views;
    private final SupportChatProperties properties;
    private final SupportOrderLookup orderLookup;

    @Transactional
    public SupportConversationDetailResponse start(UUID userId, StartConversationRequest request) {
        User user = core.loadUser(userId);
        int max = properties.maxOpenConversationsPerUser();
        if (conversationRepository.countByRequesterIdAndStatusIn(userId, ConversationStatus.ACTIVE) >= max) {
            throw new ApiException(ErrorCode.LIMIT_REACHED, "You already have " + max
                    + " open support chats. Please continue in one of them or close it first.");
        }

        SupportConversation c = new SupportConversation();
        c.setRequester(user);
        c.setRequesterRole(user.getRole());
        c.setChannel(request.channel() == null ? ChatChannel.WEB : request.channel());
        c.setCategory(request.category() == null ? SupportCategory.OTHER : request.category());
        c.setSubject(SupportCore.trimToNull(request.subject()));
        c.setStatus(ConversationStatus.BOT);
        c.setLastMessageAt(Instant.now());
        linkOrder(c, user, request.orderType(), request.orderId());
        c = conversationRepository.saveAndFlush(c);
        log.info("Support conversation started: conversationId={} userId={} channel={} category={}",
                c.getId(), userId, c.getChannel(), c.getCategory());

        String text = SupportCore.trimToNull(request.message());
        if (text != null) {
            core.append(c, SenderType.USER, user, user.getFullName(), text, null, List.of(),
                    SupportCore.trimToNull(request.clientMessageId()), false);
        }
        if (properties.botEnabled() && !request.requestAgent()) {
            if (text == null) {
                core.greet(c);
            } else {
                core.botTurn(c, text, null);
            }
        } else {
            core.handoff(c);
        }
        core.publish(c);
        return new SupportConversationDetailResponse(views.forRequester(c), core.messagesAfter(c.getId(), 0));
    }

    @Transactional(readOnly = true)
    public PageResponse<SupportConversationResponse> list(UUID userId, boolean activeOnly, Pageable pageable) {
        Page<SupportConversation> page = activeOnly
                ? conversationRepository.findByRequesterIdAndStatusIn(userId, ConversationStatus.ACTIVE, pageable)
                : conversationRepository.findByRequesterId(userId, pageable);
        return PageResponse.from(page.map(views::forRequester));
    }

    /** Conversation with its newest messages (scroll back with {@link #messages} and {@code beforeId}). */
    @Transactional(readOnly = true)
    public SupportConversationDetailResponse get(UUID userId, UUID conversationId, Integer limit) {
        SupportConversation c = own(userId, core.load(conversationId));
        return new SupportConversationDetailResponse(views.forRequester(c), core.page(c.getId(), null, null, limit));
    }

    @Transactional(readOnly = true)
    public List<SupportMessageResponse> messages(UUID userId, UUID conversationId, Long afterId, Long beforeId,
                                                 Integer limit) {
        SupportConversation c = own(userId, core.load(conversationId));
        return core.page(c.getId(), afterId, beforeId, limit);
    }

    /**
     * Sends a message. While the chatbot handles the chat its answer is included in the response (and pushed over
     * STOMP); otherwise the assigned agent is notified. Retries with the same {@code clientMessageId} are idempotent.
     */
    @Transactional
    public SupportConversationDetailResponse send(UUID userId, UUID conversationId, SendMessageRequest request) {
        SupportConversation c = own(userId, core.lock(conversationId));
        String clientId = SupportCore.trimToNull(request.clientMessageId());
        Optional<SupportConversationDetailResponse> duplicate = duplicate(c, clientId);
        if (duplicate.isPresent()) {
            return duplicate.get();
        }
        requireOpen(c);

        long before = c.getLastMessageId();
        User user = c.getRequester();
        String text = SupportCore.trimToNull(request.body());
        String payload = SupportCore.trimToNull(request.quickReplyPayload());
        StoredFile attachment = core.claimAttachment(request.attachmentFileId(), userId);
        String shown = text != null ? text : payload != null ? core.quickReplyLabel(c.getId(), payload) : null;

        reopenIfResolved(c);
        core.append(c, SenderType.USER, user, user.getFullName(), shown, attachment, List.of(), clientId, true);
        if (c.getStatus() == ConversationStatus.BOT) {
            if (properties.botEnabled()) {
                core.botTurn(c, text, payload);
            } else {
                core.handoff(c);
            }
        }
        core.publish(c);
        return new SupportConversationDetailResponse(views.forRequester(c), core.messagesAfter(c.getId(), before));
    }

    /** "Talk to a human": leaves the chatbot and queues the chat for the next free agent. */
    @Transactional
    public SupportConversationDetailResponse escalate(UUID userId, UUID conversationId) {
        SupportConversation c = own(userId, core.lock(conversationId));
        requireOpen(c);
        long before = c.getLastMessageId();
        if (c.getStatus() == ConversationStatus.RESOLVED && c.getAssignedAgent() != null
                && SupportCore.isAgentUser(c.getAssignedAgent())) {
            reopenIfResolved(c);
        } else {
            core.handoff(c);
        }
        core.publish(c);
        return new SupportConversationDetailResponse(views.forRequester(c), core.messagesAfter(c.getId(), before));
    }

    @Transactional
    public SupportConversationResponse markRead(UUID userId, UUID conversationId, MarkReadRequest request) {
        SupportConversation c = own(userId, core.lock(conversationId));
        core.markRead(c, false, userId, request == null ? null : request.lastReadMessageId());
        return views.forRequester(c);
    }

    @Transactional
    public SupportConversationResponse close(UUID userId, UUID conversationId) {
        SupportConversation c = own(userId, core.lock(conversationId));
        if (c.getStatus().isClosed()) {
            return views.forRequester(c);
        }
        boolean freesAgent = c.getStatus() == ConversationStatus.ASSIGNED;
        UUID agentId = c.getAssignedAgent() == null ? null : c.getAssignedAgent().getId();
        core.close(c, ClosedBy.REQUESTER, "Chat closed by " + SupportViews.firstName(c.getRequester().getFullName())
                + ".");
        core.publish(c, agentId);
        if (freesAgent) {
            core.drainQueue();
        }
        return views.forRequester(c);
    }

    @Transactional
    public SupportConversationResponse rate(UUID userId, UUID conversationId, RateConversationRequest request) {
        SupportConversation c = own(userId, core.lock(conversationId));
        if (!c.getStatus().isRateable()) {
            throw new ApiException(ErrorCode.SUPPORT_CONVERSATION_STATE_CONFLICT,
                    "A chat can be rated once it is resolved or closed.");
        }
        if (c.getRating() != null) {
            throw new ApiException(ErrorCode.SUPPORT_CONVERSATION_STATE_CONFLICT, "This chat was already rated.");
        }
        c.setRating(request.rating());
        c.setRatingComment(SupportCore.trimToNull(request.comment()));
        c.setRatedAt(Instant.now());
        core.publish(c);
        return views.forRequester(c);
    }

    // ---------------------------------------------------------------- helpers

    private void linkOrder(SupportConversation c, User user, OrderType orderType, UUID orderId) {
        if (orderId == null) {
            return;
        }
        c.setOrderId(orderId);
        c.setOrderType(orderType);
        if (user.getRole() == Role.CUSTOMER) {
            OrderSnapshot order = orderLookup.find(user.getId(), orderType, orderId)
                    .orElseThrow(() -> new ApiException(ErrorCode.ORDER_NOT_FOUND));
            c.setOrderType(order.type());
            c.setOrderNumber(order.orderNumber());
            if (c.getCategory() == SupportCategory.OTHER) {
                c.setCategory(SupportCategory.ORDER_ISSUE);
            }
        }
    }

    /** A user reply to a resolved chat reopens it: back to the same agent if possible, else to the chatbot. */
    private void reopenIfResolved(SupportConversation c) {
        if (c.getStatus() != ConversationStatus.RESOLVED) {
            return;
        }
        c.setResolvedAt(null);
        if (c.getAssignedAgent() != null && SupportCore.isAgentUser(c.getAssignedAgent())) {
            c.setStatus(ConversationStatus.ASSIGNED);
        } else {
            c.setAssignedAgent(null);
            c.setStatus(ConversationStatus.BOT);
            c.setBotFallbackCount(0);
        }
    }

    private Optional<SupportConversationDetailResponse> duplicate(SupportConversation c, String clientId) {
        if (clientId == null) {
            return Optional.empty();
        }
        return messageRepository.findByConversationIdAndClientMessageId(c.getId(), clientId)
                .map(SupportMessage::getId)
                .map(id -> new SupportConversationDetailResponse(views.forRequester(c),
                        core.messagesAfter(c.getId(), id - 1)));
    }

    private static void requireOpen(SupportConversation c) {
        if (c.getStatus().isClosed()) {
            throw new ApiException(ErrorCode.SUPPORT_CONVERSATION_CLOSED);
        }
    }

    private static SupportConversation own(UUID userId, SupportConversation c) {
        if (!c.isRequester(userId)) {
            throw new ApiException(ErrorCode.SUPPORT_CONVERSATION_NOT_FOUND);
        }
        return c;
    }
}

