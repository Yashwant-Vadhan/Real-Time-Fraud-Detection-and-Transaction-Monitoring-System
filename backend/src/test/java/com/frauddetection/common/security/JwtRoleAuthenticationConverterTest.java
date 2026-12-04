package com.frauddetection.common.security;

import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtRoleAuthenticationConverterTest {

    @Test
    void convertMapsActiveUserRoleAuthority() {
        UUID userId = UUID.randomUUID();
        JwtRoleAuthenticationConverter converter = new JwtRoleAuthenticationConverter(id -> id.equals(userId));
        Jwt jwt = jwtWithSubjectAndRole(userId.toString(), "CUSTOMER");

        AbstractAuthenticationToken auth = converter.convert(jwt);

        assertThat(auth).isNotNull();
        assertThat(auth.getName()).isEqualTo(userId.toString());
        assertThat(auth.getAuthorities())
                .extracting("authority")
                .containsExactly("ROLE_CUSTOMER");
    }

    @Test
    void convertRejectsDisabledOrMissingUser() {
        UUID userId = UUID.randomUUID();
        JwtRoleAuthenticationConverter converter = new JwtRoleAuthenticationConverter(id -> false);
        Jwt jwt = jwtWithSubjectAndRole(userId.toString(), "CUSTOMER");

        assertThatThrownBy(() -> converter.convert(jwt))
                .isInstanceOf(DisabledException.class);
    }

    @Test
    void convertRejectsMissingOrNonUuidSubject() {
        JwtRoleAuthenticationConverter converter = new JwtRoleAuthenticationConverter(id -> true);

        assertThatThrownBy(() -> converter.convert(jwtWithSubjectAndRole("not-a-uuid", "CUSTOMER")))
                .isInstanceOf(BadCredentialsException.class);
        assertThatThrownBy(() -> converter.convert(jwtWithSubjectAndRole("", "CUSTOMER")))
                .isInstanceOf(BadCredentialsException.class);
    }

    private static Jwt jwtWithSubjectAndRole(String subject, String role) {
        return Jwt.withTokenValue("test-token")
                .header("alg", "HS256")
                .subject(subject)
                .claim("role", role)
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();
    }
}
