package com.delivery.fleet.repository;

import com.delivery.fleet.model.DeliveryVehicle;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface DeliveryVehicleRepository extends JpaRepository<DeliveryVehicle, UUID> {

    List<DeliveryVehicle> findByPersonIdOrderByCreatedAtAsc(UUID personId);

    boolean existsByRegistrationNumber(String registrationNumber);

    long countByPersonId(UUID personId);
}

