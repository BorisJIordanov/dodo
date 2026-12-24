package com.dodo.security;

import com.dodo.common.ConflictException;
import com.dodo.common.InvalidInputException;
import com.dodo.common.NotFoundException;
import com.dodo.vehicle.UserAccount;
import com.dodo.vehicle.UserAccountRepository;
import com.dodo.vehicle.UserRole;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Creates accounts, signs people in and changes passwords. */
@Service
public class AccountService {

    private static final int MIN_PASSWORD_LENGTH = 10;
    /** BCrypt cannot use more than this. */
    private static final int MAX_PASSWORD_BYTES = 72;

    private final UserAccountRepository users;
    private final PasswordEncoder passwords;
    private final AuthenticationManager authentication;
    private final TokenService tokens;
    private final DeviceSignInRepository devices;

    AccountService(UserAccountRepository users, PasswordEncoder passwords, AuthenticationManager authentication,
            TokenService tokens, DeviceSignInRepository devices) {
        this.users = users;
        this.passwords = passwords;
        this.authentication = authentication;
        this.tokens = tokens;
        this.devices = devices;
    }

    public TokenService.Token signIn(String email, String password) {
        return tokens.issueFor(authenticate(email, password));
    }

    UserAccount authenticate(String email, String password) {
        Authentication result = authentication.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(email, password));
        return users.findById(UUID.fromString(result.getName())).orElseThrow();
    }

    /** @param password null for a person who will not sign in */
    @Transactional
    public UserAccount create(String name, String email, UserRole role, String password) {
        UserAccount user = new UserAccount(name, email, role);
        if (users.findByEmail(user.email()).isPresent()) {
            throw new ConflictException("There is already an account with that email");
        }
        if (password != null) {
            user.changePasswordHash(hash(password));
        }
        return users.save(user);
    }

    /** Signs out every phone too, in case the password is changed because somebody else knew it. */
    @Transactional
    public void changePassword(UUID userId, String currentPassword, String newPassword) {
        UserAccount user = users.findById(userId).orElseThrow(() -> new NotFoundException("User", userId));
        if (!passwords.matches(currentPassword, user.passwordHash().orElseThrow())) {
            throw new InvalidInputException("The current password is wrong");
        }
        user.changePasswordHash(hash(newPassword));
        devices.deleteAllOf(userId);
    }

    private String hash(String password) {
        if (password.length() < MIN_PASSWORD_LENGTH
                || password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw new InvalidInputException("Password must have at least " + MIN_PASSWORD_LENGTH
                    + " characters and at most " + MAX_PASSWORD_BYTES + " bytes");
        }
        return passwords.encode(password);
    }
}
