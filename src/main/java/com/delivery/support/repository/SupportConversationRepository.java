package com.delivery.support.repository;

import com.delivery.support.model.ConversationStatus;
import com.delivery.support.model.SupportConversation;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SupportConversationRepository extends JpaRepository<SupportConversation, UUID>,
        JpaSpecificationExecutor<SupportConversation> {

    /** Row lock; serializes messages, assignment, transfer and closing of one conversation. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from SupportConversation c where c.id = :id")
    Optional<SupportConversation> findByIdForUpdate(@Param("id") UUID id);

    @Override
    @EntityGraph(attributePaths = {"requester", "assignedAgent"})
    Page<SupportConversation> findAll(Specification<SupportConversation> spec, Pageable pageable);

    @EntityGraph(attributePaths = {"requester", "assignedAgent"})
    Page<SupportConversation> findByRequesterId(UUID requesterId, Pageable pageable);

    @EntityGraph(attributePaths = {"requester", "assignedAgent"})
    Page<SupportConversation> findByRequesterIdAndStatusIn(UUID requesterId, Collection<ConversationStatus> statuses,
                                                           Pageable pageable);

    long countByRequesterIdAndStatusIn(UUID requesterId, Collection<ConversationStatus> statuses);

    long countByAssignedAgentIdAndStatus(UUID agentId, ConversationStatus status);

    /** {@code [agentId, count]} of conversations currently assigned to the given agents. */
    @Query("""
            select c.assignedAgent.id, count(c) from SupportConversation c
            where c.status = com.delivery.support.model.ConversationStatus.ASSIGNED
              and c.assignedAgent.id in :agentIds
            group by c.assignedAgent.id
            """)
    List<Object[]> countActiveByAgent(@Param("agentIds") Collection<UUID> agentIds);

    /** Waiting conversations, longest waiting first. */
    @Query("""
            select c.id from SupportConversation c
            where c.status = com.delivery.support.model.ConversationStatus.WAITING_FOR_AGENT
            order by c.handoffRequestedAt, c.id
            """)
    List<UUID> findWaitingIds(Pageable pageable);

    /** Idle bot / resolved conversations to close automatically. */
    @Query("""
            select c.id from SupportConversation c
            where c.status in :statuses and c.lastMessageAt < :before
            order by c.lastMessageAt
            """)
    List<UUID> findIdleIds(@Param("statuses") Collection<ConversationStatus> statuses,
                           @Param("before") Instant before, Pageable pageable);

    @Query("select c.status, count(c) from SupportConversation c group by c.status")
    List<Object[]> countByStatus();

    /** {@code [average rating, rated conversations]}. */
    @Query("select avg(c.rating), count(c.rating) from SupportConversation c where c.rating is not null")
    List<Object[]> ratingSummary();
}

