package com.frauddetection.audit.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Strips sensitive keys (password, hash, token, secret) from audit detail payloads.
 */
final class AuditDetailsSanitizer {

    private static final List<String> FORBIDDEN_KEY_FRAGMENTS = List.of("password", "hash", "token", "secret");

    private AuditDetailsSanitizer() {
    }

    static Map<String, Object> sanitize(Map<String, Object> rawDetails) {
        if (rawDetails == null) {
            return null;
        }
        Map<String, Object> sanitized = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : rawDetails.entrySet()) {
            String key = entry.getKey();
            if (key == null || isSensitiveKey(key)) {
                continue;
            }
            sanitized.put(key, sanitizeValue(entry.getValue()));
        }
        return Collections.unmodifiableMap(sanitized);
    }

    private static boolean isSensitiveKey(String key) {
        String lower = key.toLowerCase(Locale.ROOT);
        for (String fragment : FORBIDDEN_KEY_FRAGMENTS) {
            if (lower.contains(fragment)) {
                return true;
            }
        }
        return false;
    }

    @SuppressWarnings("unchecked")
    private static Object sanitizeValue(Object value) {
        if (value instanceof Map<?, ?> nestedMap) {
            Map<String, Object> converted = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : nestedMap.entrySet()) {
                if (entry.getKey() != null) {
                    converted.put(String.valueOf(entry.getKey()), entry.getValue());
                }
            }
            return sanitize(converted);
        }
        if (value instanceof List<?> list) {
            List<Object> sanitizedList = new ArrayList<>(list.size());
            for (Object item : list) {
                sanitizedList.add(sanitizeValue(item));
            }
            return Collections.unmodifiableList(sanitizedList);
        }
        return value;
    }
}
