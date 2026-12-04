package com.frauddetection.common.security;

import jakarta.annotation.PostConstruct;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/**
 * Exact-origin CORS settings bound from {@code app.cors.*}. Wildcard {@code *} is forbidden.
 */
@ConfigurationProperties(prefix = "app.cors")
public class CorsProperties {

    private List<String> allowedOrigins = new ArrayList<>();

    @PostConstruct
    void validate() {
        for (String origin : allowedOrigins) {
            if ("*".equals(origin.trim())) {
                throw new IllegalStateException("APP_CORS_ALLOWED_ORIGINS must not contain wildcard '*'.");
            }
        }
    }

    public List<String> getAllowedOrigins() {
        return allowedOrigins;
    }

    public void setAllowedOrigins(List<String> allowedOrigins) {
        this.allowedOrigins = allowedOrigins != null ? allowedOrigins : new ArrayList<>();
    }
}
