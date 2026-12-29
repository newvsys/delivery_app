package com.delivery.support.repository;

import com.delivery.support.model.SenderType;
import com.delivery.support.model.SupportMessage;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SupportMessageRepository extends JpaRepository<SupportMessage, Long> {

    Optional<SupportMessage> findByConversationIdAndClientMessageId(UUID conversationId, String clientMessageId);

    /** Unread messages of one side: those after its read pointer written by the other side. */
    long countByConversationIdAndIdGreaterThanAndSenderTypeIn(UUID conversationId, Long afterId,
                                                              Collection<SenderType> senderTypes);

    /** Newest messages older than {@code beforeId} first (the service reverses them). */
    @Query("""
            select m from SupportMessage m left join fetch m.attachment
            where m.conversation.id = :conversationId and m.id < :beforeId
            order by m.id desc
            """)
    List<SupportMessage> findBefore(@Param("conversationId") UUID conversationId, @Param("beforeId") long beforeId,
                                    Pageable pageable);

    /** Messages newer than {@code afterId}, oldest first (catch-up after a reconnect / polling). */
    @Query("""
            select m from SupportMessage m left join fetch m.attachment
            where m.conversation.id = :conversationId and m.id > :afterId
            order by m.id asc
            """)
    List<SupportMessage> findAfter(@Param("conversationId") UUID conversationId, @Param("afterId") long afterId,
                                   Pageable pageable);
}


