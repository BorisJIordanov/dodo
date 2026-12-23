package com.dodo.vehicle;

import com.dodo.common.PersistentEntity;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/** A registered user. */
@Entity
public class UserAccount extends PersistentEntity {

    private String name;
    private String email;
    @Enumerated(EnumType.STRING)
    private UserRole role;
    private String passwordHash;

    protected UserAccount() {
    }

    public UserAccount(String name, String email, UserRole role) {
        this.name = Objects.requireNonNull(name, "name");
        this.email = normaliseEmail(email);
        this.role = Objects.requireNonNull(role, "role");
    }

    /** Emails differ only in letter case for the same person, so they are compared in lower case. */
    public static String normaliseEmail(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    public void changePasswordHash(String newPasswordHash) {
        passwordHash = Objects.requireNonNull(newPasswordHash, "newPasswordHash");
    }

    /** Empty for a person who cannot sign in. */
    public Optional<String> passwordHash() {
        return Optional.ofNullable(passwordHash);
    }

    public String name() {
        return name;
    }

    public String email() {
        return email;
    }

    public UserRole role() {
        return role;
    }
}
