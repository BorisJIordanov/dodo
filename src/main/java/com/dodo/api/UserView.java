package com.dodo.api;

import com.dodo.vehicle.UserAccount;
import com.dodo.vehicle.UserRole;
import java.util.UUID;

record UserView(UUID id, String name, String email, UserRole role, boolean canSignIn) {

    static UserView of(UserAccount user) {
        return new UserView(user.id(), user.name(), user.email(), user.role(), user.passwordHash().isPresent());
    }
}
