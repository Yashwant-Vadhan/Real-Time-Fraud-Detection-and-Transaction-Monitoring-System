package com.frauddetection.support;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TestJwtHelperTest {

    private static final String TEST_SECRET = "unit-test-only-jwt-secret-key-at-least-32-bytes-long";
    private static final String OTHER_SECRET = "different-unit-test-only-secret-key-32-bytes-minimum";

    @Test
    void mintsValidHs256CustomerAndAdminTokensWithExpectedClaims() {
        MutableClock clock = new MutableClock();
        TestJwtHelper helper = new TestJwtHelper(TEST_SECRET, 60, clock);
        JwtDecoder decoder = buildDecoder(TEST_SECRET, clock);

        UUID customerUserId = UUID.randomUUID();
        String customerToken = helper.tokenForCustomer(customerUserId);
        Jwt decodedCustomer = decoder.decode(customerToken);

        assertThat(decodedCustomer.getClaimAsString("iss")).isEqualTo(TestJwtHelper.DEFAULT_ISSUER);
        assertThat(decodedCustomer.getSubject()).isEqualTo(customerUserId.toString());
        assertThat(decodedCustomer.getClaimAsString("role")).isEqualTo("CUSTOMER");
        assertThat(decodedCustomer.getIssuedAt()).isEqualTo(clock.instant());
        assertThat(decodedCustomer.getExpiresAt()).isEqualTo(clock.instant().plus(Duration.ofMinutes(60)));
        assertThat(helper.bearerHeader(customerToken)).isEqualTo("Bearer " + customerToken);

        UUID adminUserId = UUID.randomUUID();
        Jwt decodedAdmin = decoder.decode(helper.tokenForAdmin(adminUserId));
        assertThat(decodedAdmin.getSubject()).isEqualTo(adminUserId.toString());
        assertThat(decodedAdmin.getClaimAsString("role")).isEqualTo("ADMIN");
    }

    @Test
    void supportsExpiredWrongIssuerAndDifferentSecretTokensForSecurityTests() {
        MutableClock clock = new MutableClock();
        TestJwtHelper helper = new TestJwtHelper(TEST_SECRET, 60, clock);
        JwtDecoder decoder = buildDecoder(TEST_SECRET, clock);
        UUID userId = UUID.randomUUID();

        String wrongIssuerToken = helper.tokenWithIssuer(userId, "CUSTOMER", "untrusted-issuer");
        assertThat(decoder.decode(wrongIssuerToken).getClaimAsString("iss")).isEqualTo("untrusted-issuer");

        String tamperedToken = helper.tokenWithDifferentSecret(userId, "ADMIN", OTHER_SECRET);
        assertThatThrownBy(() -> decoder.decode(tamperedToken)).isInstanceOf(JwtException.class);

        String expiredToken = helper.expiredToken(userId, "CUSTOMER");
        assertThatThrownBy(() -> decoder.decode(expiredToken)).isInstanceOf(JwtException.class);
    }

    private static JwtDecoder buildDecoder(String secret, Clock clock) {
        SecretKeySpec key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        JwtTimestampValidator validator = new JwtTimestampValidator(Duration.ZERO);
        validator.setClock(clock);
        decoder.setJwtValidator(validator);
        return decoder;
    }
}
