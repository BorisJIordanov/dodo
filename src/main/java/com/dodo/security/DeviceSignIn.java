package com.dodo.security;

import com.dodo.common.PersistentEntity;
import com.dodo.vehicle.UserAccount;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/** A phone that stays signed in. Every use gives it more time, so only a forgotten phone is signed out. */
@Entity
public class DeviceSignIn extends PersistentEntity {

    static final Duration UNUSED_LIFETIME = Duration.ofDays(90);

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private UserAccount user;
    private String tokenHash;
    private Instant expiresAt;

    protected DeviceSignIn() {
    }

    DeviceSignIn(UserAccount user, String tokenHash, Instant now) {
        this.user = Objects.requireNonNull(user, "user");
        this.tokenHash = Objects.requireNonNull(tokenHash, "tokenHash");
        use(now);
    }

    final void use(Instant now) {
        expiresAt = now.plus(UNUSED_LIFETIME);
    }

    boolean isValidAt(Instant now) {
        return now.isBefore(expiresAt);
    }

    UserAccount user() {
        return user;
    }
}
