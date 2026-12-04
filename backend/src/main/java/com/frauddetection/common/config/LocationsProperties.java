package com.frauddetection.common.config;

import jakarta.validation.constraints.NotEmpty;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.util.List;

@Validated
@ConfigurationProperties(prefix = "app.locations")
public class LocationsProperties {

    @NotEmpty
    private List<String> allowed = List.of();

    public List<String> getAllowed() {
        return allowed;
    }

    public void setAllowed(List<String> allowed) {
        this.allowed = allowed == null ? List.of() : List.copyOf(allowed);
    }

    public String findCanonical(String location) {
        if (location == null) {
            return null;
        }
        String trimmed = location.trim();
        for (String candidate : allowed) {
            if (candidate.equalsIgnoreCase(trimmed)) {
                return candidate;
            }
        }
        return null;
    }
}
