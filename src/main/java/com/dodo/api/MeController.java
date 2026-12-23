package com.dodo.api;

import com.dodo.common.NotFoundException;
import com.dodo.security.AccountService;
import com.dodo.vehicle.UserAccountRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** What every signed-in person can see and change about themselves. */
@RestController
@RequestMapping("/api/me")
class MeController {

    private final UserAccountRepository users;
    private final AccountService accounts;

    MeController(UserAccountRepository users, AccountService accounts) {
        this.users = users;
        this.accounts = accounts;
    }

    @GetMapping
    UserView me(@AuthenticationPrincipal Jwt token) {
        UUID id = userId(token);
        return users.findById(id).map(UserView::of).orElseThrow(() -> new NotFoundException("User", id));
    }

    @PutMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void changePassword(@AuthenticationPrincipal Jwt token, @Valid @RequestBody PasswordChange request) {
        accounts.changePassword(userId(token), request.currentPassword(), request.newPassword());
    }

    private static UUID userId(Jwt token) {
        return UUID.fromString(token.getSubject());
    }

    record PasswordChange(@NotBlank String currentPassword, @NotBlank String newPassword) {

        @Override
        public String toString() {
            return "PasswordChange[]";
        }
    }
}
