package com.frauddetection.support;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Generates HS256 JWT tokens matching DESIGN section 4.1 for integration and security tests.
 */
public class TestJwtHelper {

    public static final String DEFAULT_ISSUER = "fraud-detection-system";

    private final JwtEncoder encoder;
    private final Duration defaultExpiry;
    private final Clock clock;

    public TestJwtHelper(String jwtSecret, long expiryMinutes, Clock clock) {
        this.encoder = buildEncoder(jwtSecret);
        this.defaultExpiry = Duration.ofMinutes(expiryMinutes);
        this.clock = clock;
    }

    /** Creates a valid JWT for a CUSTOMER user. */
    public String tokenForCustomer(UUID userId) {
        return token(userId, "CUSTOMER");
    }

    /** Creates a valid JWT for an ADMIN user. */
    public String tokenForAdmin(UUID userId) {
        return token(userId, "ADMIN");
    }

    /** Creates a valid JWT for the given user and role using the injected test clock. */
    public String token(UUID userId, String role) {
        Instant now = clock.instant();
        return encode(encoder, DEFAULT_ISSUER, userId, role, now, now.plus(defaultExpiry));
    }

    /** Creates a JWT with explicit timestamps for boundary testing. */
    public String token(UUID userId, String role, Instant issuedAt, Instant expiresAt) {
        return encode(encoder, DEFAULT_ISSUER, userId, role, issuedAt, expiresAt);
    }

    /** Creates an already-expired JWT relative to the current test clock. */
    public String expiredToken(UUID userId, String role) {
        Instant now = clock.instant();
        return encode(encoder, DEFAULT_ISSUER, userId, role, now.minus(Duration.ofHours(2)), now.minusSeconds(1));
    }

    /** Creates a JWT with a custom issuer to test wrong-issuer rejection. */
    public String tokenWithIssuer(UUID userId, String role, String issuer) {
        Instant now = clock.instant();
        return encode(encoder, issuer, userId, role, now, now.plus(defaultExpiry));
    }

    /** Creates a JWT signed with a different secret to test tampered-signature rejection. */
    public String tokenWithDifferentSecret(UUID userId, String role, String otherSecret) {
        Instant now = clock.instant();
        return encode(buildEncoder(otherSecret), DEFAULT_ISSUER, userId, role, now, now.plus(defaultExpiry));
    }

    /** Formats a JWT as an Authorization Bearer header value. */
    public String bearerHeader(String token) {
        return "Bearer " + token;
    }

    private static JwtEncoder buildEncoder(String secret) {
        byte[] keyBytes = secret.getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length < 32) {
            throw new IllegalArgumentException("JWT secret must be at least 32 bytes for HS256");
        }
        return new NimbusJwtEncoder(new ImmutableSecret<>(keyBytes));
    }

    private static String encode(
            JwtEncoder targetEncoder,
            String issuer,
            UUID userId,
            String role,
            Instant issuedAt,
            Instant expiresAt) {
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .subject(userId.toString())
                .claim("role", role)
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .build();
        return targetEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }
}
