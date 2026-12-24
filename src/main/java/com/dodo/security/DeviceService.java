package com.dodo.security;

import com.dodo.common.ConflictException;
import com.dodo.vehicle.UserAccount;
import com.dodo.vehicle.UserRole;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Keeps drivers' phones signed in, because nobody can type a password while driving. The phone holds
 * a long random token and exchanges it for the usual short ones.
 */
@Service
public class DeviceService {

    private static final int TOKEN_BYTES = 32;

    private final DeviceSignInRepository devices;
    private final AccountService accounts;
    private final TokenService tokens;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    DeviceService(DeviceSignInRepository devices, AccountService accounts, TokenService tokens, Clock clock) {
        this.devices = devices;
        this.accounts = accounts;
        this.tokens = tokens;
        this.clock = clock;
    }

    /** Staff sign in for a working day only, because their accounts can do much more. */
    @Transactional
    public Device signIn(String email, String password) {
        UserAccount user = accounts.authenticate(email, password);
        if (user.role() != UserRole.DRIVER) {
            throw new ConflictException("Only drivers can stay signed in on a phone");
        }
        Instant now = clock.instant();
        devices.deleteExpiredOf(user.id(), now);
        byte[] bytes = new byte[TOKEN_BYTES];
        random.nextBytes(bytes);
        String deviceToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        devices.save(new DeviceSignIn(user, hash(deviceToken), now));
        return new Device(deviceToken, tokens.issueFor(user));
    }

    @Transactional
    public TokenService.Token renew(String deviceToken) {
        Instant now = clock.instant();
        DeviceSignIn device = devices.findByTokenHash(hash(deviceToken))
                .filter(found -> found.isValidAt(now) && found.user().role() == UserRole.DRIVER)
                .orElseThrow(() -> new BadCredentialsException("Unknown or expired device"));
        device.use(now);
        return tokens.issueFor(device.user());
    }

    /** Does nothing for a device that is already signed out. */
    @Transactional
    public void signOut(String deviceToken) {
        devices.deleteByTokenHash(hash(deviceToken));
    }

    /** The token is long and random, so a fast hash is enough. */
    private static String hash(String deviceToken) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(deviceToken.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    public record Device(String deviceToken, TokenService.Token token) {

        @Override
        public String toString() {
            return "Device[]";
        }
    }
}
