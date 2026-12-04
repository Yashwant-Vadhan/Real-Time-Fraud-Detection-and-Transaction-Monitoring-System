package com.frauddetection.analytics.config;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.validation.annotation.Validated;

import java.time.ZoneId;

@Validated
@ConfigurationProperties(prefix = "app.analytics")
public class AnalyticsProperties {

    @NotBlank
    private String timezone = "Asia/Kolkata";

    public String getTimezone() {
        return timezone;
    }

    public void setTimezone(String timezone) {
        this.timezone = timezone;
    }

    public ZoneId zoneId() {
        return ZoneId.of(timezone);
    }

    @Configuration
    @EnableConfigurationProperties(AnalyticsProperties.class)
    public static class AnalyticsPropertiesConfiguration {
    }
}
