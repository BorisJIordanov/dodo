package com.dodo.security;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface DeviceSignInRepository extends JpaRepository<DeviceSignIn, UUID> {

    Optional<DeviceSignIn> findByTokenHash(String tokenHash);

    @Modifying
    @Query("delete from DeviceSignIn d where d.tokenHash = :tokenHash")
    void deleteByTokenHash(String tokenHash);

    @Modifying
    @Query("delete from DeviceSignIn d where d.user.id = :userId")
    void deleteAllOf(UUID userId);

    @Modifying
    @Query("delete from DeviceSignIn d where d.user.id = :userId and d.expiresAt <= :now")
    void deleteExpiredOf(UUID userId, Instant now);
}
