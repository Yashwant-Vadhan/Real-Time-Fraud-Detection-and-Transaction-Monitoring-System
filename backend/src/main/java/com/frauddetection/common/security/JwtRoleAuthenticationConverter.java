package com.frauddetection.common.security;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Reloads user active status on each request, rejects disabled or missing accounts,
 * and maps the {@code role} JWT claim to {@code ROLE_<role>} authorities.
 */
public class JwtRoleAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    private final ActiveUserLookup activeUserLookup;

    public JwtRoleAuthenticationConverter(ActiveUserLookup activeUserLookup) {
        this.activeUserLookup = Objects.requireNonNull(activeUserLookup, "activeUserLookup must not be null");
    }

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        UUID userId = parseUserId(jwt.getSubject());
        if (!activeUserLookup.isActive(userId)) {
            throw new DisabledException("User account is disabled or missing.");
        }
        String role = jwt.getClaimAsString("role");
        List<GrantedAuthority> authorities = (role != null && !role.isBlank())
                ? List.of(new SimpleGrantedAuthority("ROLE_" + role))
                : List.of();
        return new JwtAuthenticationToken(jwt, authorities, jwt.getSubject());
    }

    private static UUID parseUserId(String subject) {
        if (subject == null || subject.isBlank()) {
            throw new BadCredentialsException("Missing token subject.");
        }
        try {
            return UUID.fromString(subject);
        } catch (IllegalArgumentException ex) {
            throw new BadCredentialsException("Invalid token subject.", ex);
        }
    }
}
