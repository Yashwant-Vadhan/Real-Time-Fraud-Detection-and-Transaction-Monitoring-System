package com.frauddetection.common.security;

import jakarta.annotation.PostConstruct;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.nio.charset.StandardCharsets;

/**
 * JWT settings bound from {@code app.jwt.*}. Startup fails if {@code secret} is missing or shorter than 32 bytes.
 */
@ConfigurationProperties(prefix = "app.jwt")
public class JwtProperties {

    public static final int MIN_SECRET_BYTES = 32;
    public static final String DEFAULT_ISSUER = "fraud-detection-system";

    private String secret;
    private long expiryMinutes = 60;
    private String issuer = DEFAULT_ISSUER;

    @PostConstruct
    void validate() {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("APP_JWT_SECRET must be set and at least 32 bytes.");
        }
        int length = secret.getBytes(StandardCharsets.UTF_8).length;
        if (length < MIN_SECRET_BYTES) {
            throw new IllegalStateException(
                    "APP_JWT_SECRET must be at least " + MIN_SECRET_BYTES + " bytes, got " + length + ".");
        }
        if (expiryMinutes <= 0) {
            throw new IllegalStateException("app.jwt.expiry-minutes must be positive.");
        }
    }

    public String getSecret() {
        return secret;
    }

    public void setSecret(String secret) {
        this.secret = secret;
    }

    public long getExpiryMinutes() {
        return expiryMinutes;
    }

    public void setExpiryMinutes(long expiryMinutes) {
        this.expiryMinutes = expiryMinutes;
    }

    public String getIssuer() {
        return issuer;
    }

    public void setIssuer(String issuer) {
        this.issuer = issuer;
    }
}
