package com.dodo.security;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("dodo.security")
record SecurityProperties(String jwtSecret, Duration tokenLifetime, String adminEmail, String adminPassword) {

    SecurityProperties {
        if (jwtSecret == null || jwtSecret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("Set JWT_SECRET to at least 32 random bytes");
        }
    }

    SecretKey signingKey() {
        return new SecretKeySpec(jwtSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    /** Keeps the secrets out of logs. */
    @Override
    public String toString() {
        return "SecurityProperties[tokenLifetime=" + tokenLifetime + "]";
    }
}
