package com.delivery.user.repository;

import com.delivery.user.model.Role;
import com.delivery.user.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByEmail(String email);

    Optional<User> findByPhone(String phone);

    boolean existsByEmail(String email);

    boolean existsByPhone(String phone);

    boolean existsByRole(Role role);

    /** Atomically increments the failed-attempt counter (safe under concurrent logins). */
    @Modifying
    @Query("update User u set u.failedLoginAttempts = u.failedLoginAttempts + 1 where u.id = :id")
    int incrementFailedAttempts(@Param("id") UUID id);

    /** Locks the account if the counter reached the threshold; returns 1 if the account was locked. */
    @Modifying
    @Query("""
            update User u set u.lockedUntil = :until, u.failedLoginAttempts = 0
            where u.id = :id and u.failedLoginAttempts >= :maxAttempts
            """)
    int lockIfThresholdReached(@Param("id") UUID id, @Param("maxAttempts") int maxAttempts, @Param("until") Instant until);

    @Modifying
    @Query("""
            update User u set u.failedLoginAttempts = 0, u.lockedUntil = null, u.lastLoginAt = :now
            where u.id = :id
            """)
    int recordSuccessfulLogin(@Param("id") UUID id, @Param("now") Instant now);
}

