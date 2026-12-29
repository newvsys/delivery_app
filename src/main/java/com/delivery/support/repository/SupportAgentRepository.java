package com.delivery.support.repository;

import com.delivery.support.model.AgentAvailability;
import com.delivery.support.model.SupportAgent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface SupportAgentRepository extends JpaRepository<SupportAgent, UUID> {

    List<SupportAgent> findByAvailability(AgentAvailability availability);

    long countByAvailability(AgentAvailability availability);

    List<SupportAgent> findAllByOrderByDisplayNameAsc();
}

