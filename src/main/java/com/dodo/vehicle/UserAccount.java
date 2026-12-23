package com.dodo.vehicle;

import java.util.Objects;
import java.util.UUID;

/** A registered user. Two accounts are the same user when their ids match. */
public final class UserAccount {

    private final UUID id = UUID.randomUUID();
    private final String name;
    private final String email;
    private final UserRole role;

    public UserAccount(String name, String email, UserRole role) {
        this.name = Objects.requireNonNull(name, "name");
        this.email = Objects.requireNonNull(email, "email");
        this.role = Objects.requireNonNull(role, "role");
    }

    public UUID id() {
        return id;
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

    @Override
    public boolean equals(Object other) {
        return other instanceof UserAccount user && id.equals(user.id);
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }
}
