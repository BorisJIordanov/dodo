package com.dodo.api;

import com.dodo.security.AccountService;
import com.dodo.security.DeviceService;
import com.dodo.security.TokenService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
class AuthController {

    private final AccountService accounts;
    private final DeviceService devices;

    AuthController(AccountService accounts, DeviceService devices) {
        this.accounts = accounts;
        this.devices = devices;
    }

    @PostMapping("/login")
    LoginResponse login(@Valid @RequestBody LoginRequest request) {
        return LoginResponse.of(accounts.signIn(request.email(), request.password()));
    }

    /** For the phone app, which stays signed in. */
    @PostMapping("/devices")
    @ResponseStatus(HttpStatus.CREATED)
    DeviceResponse signInDevice(@Valid @RequestBody LoginRequest request) {
        DeviceService.Device device = devices.signIn(request.email(), request.password());
        return new DeviceResponse(device.deviceToken(), device.token().value(), device.token().expiresAt());
    }

    @PostMapping("/devices/token")
    LoginResponse renew(@Valid @RequestBody DeviceRequest request) {
        return LoginResponse.of(devices.renew(request.deviceToken()));
    }

    @PostMapping("/devices/sign-out")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void signOutDevice(@Valid @RequestBody DeviceRequest request) {
        devices.signOut(request.deviceToken());
    }

    record LoginRequest(@NotBlank String email, @NotBlank String password) {

        @Override
        public String toString() {
            return "LoginRequest[email=" + email + "]";
        }
    }

    record LoginResponse(String token, Instant expiresAt) {

        static LoginResponse of(TokenService.Token token) {
            return new LoginResponse(token.value(), token.expiresAt());
        }
    }

    record DeviceRequest(@NotBlank String deviceToken) {

        @Override
        public String toString() {
            return "DeviceRequest[]";
        }
    }

    record DeviceResponse(String deviceToken, String token, Instant expiresAt) {
    }
}
