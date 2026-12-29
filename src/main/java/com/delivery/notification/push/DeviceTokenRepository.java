package com.delivery.notification.push;

import com.delivery.user.model.Role;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DeviceTokenRepository extends JpaRepository<DeviceToken, UUID> {

    Optional<DeviceToken> findByToken(String token);

    /** Active tokens of the given users (token strings only). */
    @Query("select t.token from DeviceToken t where t.active = true and t.user.id in :userIds")
    List<String> findActiveTokensByUserIds(@Param("userIds") Collection<UUID> userIds);

    /** Active tokens of all active users with the role (e.g. every admin). */
    @Query("""
            select t.token from DeviceToken t
            where t.active = true and t.user.role = :role
              and t.user.status = com.delivery.user.model.UserStatus.ACTIVE
            """)
    List<String> findActiveTokensByRole(@Param("role") Role role);

    @Query("select t from DeviceToken t where t.active = true and t.user.id = :userId order by t.updatedAt desc")
    List<DeviceToken> findActiveByUserId(@Param("userId") UUID userId);

    /** Tokens FCM reported as unregistered / invalid. */
    @Modifying
    @Query("update DeviceToken t set t.active = false where t.token in :tokens")
    int deactivate(@Param("tokens") Collection<String> tokens);
}

