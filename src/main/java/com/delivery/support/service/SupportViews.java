package com.delivery.support.service;

import com.delivery.storage.model.StoredFile;
import com.delivery.storage.service.FileStorageService;
import com.delivery.support.dto.SupportConversationResponse;
import com.delivery.support.dto.SupportConversationResponse.Participant;
import com.delivery.support.dto.SupportMessageResponse;
import com.delivery.support.model.SupportConversation;
import com.delivery.support.model.SupportMessage;
import com.delivery.user.model.User;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Maps support entities to API / WebSocket views (call inside a transaction: associations are lazy). */
@Component
@RequiredArgsConstructor
public class SupportViews {

    private final FileStorageService fileStorageService;

    /** View for the user who opened the conversation (agent shown by first name only). */
    public SupportConversationResponse forRequester(SupportConversation c) {
        User requester = c.getRequester();
        User agent = c.getAssignedAgent();
        return build(c,
                new Participant(requester.getId(), requester.getFullName(), c.getRequesterRole(), null, null),
                agent == null ? null : new Participant(null, firstName(agent.getFullName()), null, null, null),
                c.getRequesterUnreadCount(), c.getAgentLastReadMessageId(),
                c.getStatus().isRateable() && c.getRating() == null);
    }

    /** View for support agents / admins (full requester contact details for follow-up). */
    public SupportConversationResponse forAgent(SupportConversation c) {
        User requester = c.getRequester();
        User agent = c.getAssignedAgent();
        return build(c,
                new Participant(requester.getId(), requester.getFullName(), c.getRequesterRole(),
                        requester.getEmail(), requester.getPhone()),
                agent == null ? null : new Participant(agent.getId(), agent.getFullName(), agent.getRole(), null, null),
                c.getAgentUnreadCount(), c.getRequesterLastReadMessageId(), false);
    }

    public SupportMessageResponse message(SupportMessage m) {
        StoredFile file = m.getAttachment();
        SupportMessageResponse.Attachment attachment = file == null ? null
                : new SupportMessageResponse.Attachment(file.getId(), fileStorageService.urlOf(file),
                file.getContentType(), file.getSizeBytes(), file.getOriginalFilename());
        return new SupportMessageResponse(m.getId(), m.getConversation().getId(), m.getSenderType(), m.getSenderId(),
                m.getSenderName(), m.getBody(), attachment,
                m.getQuickReplies() == null || m.getQuickReplies().isEmpty() ? null : m.getQuickReplies(),
                m.getClientMessageId(), m.getCreatedAt());
    }

    private static SupportConversationResponse build(SupportConversation c, Participant requester, Participant agent,
                                                     int unread, long otherSideRead, boolean canRate) {
        return new SupportConversationResponse(c.getId(), c.getStatus(), c.getCategory(), c.getChannel(),
                c.getSubject(), c.getOrderType(), c.getOrderId(), c.getOrderNumber(), requester, agent, unread,
                otherSideRead, c.getLastMessageId(), c.getLastMessageAt(), c.getLastMessagePreview(),
                c.getHandoffRequestedAt(), c.getAssignedAt(), c.getResolvedAt(), c.getClosedAt(), c.getClosedBy(),
                c.getRating(), c.getRatingComment(), canRate, c.getCreatedAt());
    }

    static String firstName(String name) {
        if (name == null || name.isBlank()) {
            return "Support";
        }
        String trimmed = name.trim();
        int space = trimmed.indexOf(' ');
        return space > 0 ? trimmed.substring(0, space) : trimmed;
    }
}

