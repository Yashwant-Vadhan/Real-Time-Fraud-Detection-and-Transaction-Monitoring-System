package com.frauddetection.common.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Security properties bound from {@code app.security.*}.
 */
@ConfigurationProperties(prefix = "app.security")
public class SecurityProperties {

    private int bcryptStrength = 12;

    public int getBcryptStrength() {
        return bcryptStrength;
    }

    public void setBcryptStrength(int bcryptStrength) {
        if (bcryptStrength < 4 || bcryptStrength > 31) {
            throw new IllegalStateException("app.security.bcrypt-strength must be between 4 and 31.");
        }
        this.bcryptStrength = bcryptStrength;
    }
}
