package com.frauddetection.audit.service;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class AuditDetailsSanitizerTest {

    @Test
    void dropsSensitiveKeysCaseInsensitivelyIncludingNestedStructures() {
        Map<String, Object> raw = Map.of(
                "email", "alice@example.com",
                "password", "plain",
                "passwordHash", "$2a$12$...",
                "accessToken", "jwt-value",
                "JWT_SECRET", "secret-val",
                "nested", Map.of(
                        "okField", "keep",
                        "refreshToken", "drop",
                        "clientSecret", "drop"),
                "items", List.of(
                        Map.of("name", "rule1", "apiToken", "drop")));

        Map<String, Object> sanitized = AuditDetailsSanitizer.sanitize(raw);

        assertThat(sanitized).containsEntry("email", "alice@example.com");
        assertThat(sanitized).doesNotContainKeys("password", "passwordHash", "accessToken", "JWT_SECRET");

        @SuppressWarnings("unchecked")
        Map<String, Object> nested = (Map<String, Object>) sanitized.get("nested");
        assertThat(nested).containsExactly(Map.entry("okField", "keep"));

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = (List<Map<String, Object>>) sanitized.get("items");
        assertThat(items.get(0)).containsExactly(Map.entry("name", "rule1"));
    }

    @Test
    void returnsNullWhenDetailsIsNull() {
        assertThat(AuditDetailsSanitizer.sanitize(null)).isNull();
    }
}
