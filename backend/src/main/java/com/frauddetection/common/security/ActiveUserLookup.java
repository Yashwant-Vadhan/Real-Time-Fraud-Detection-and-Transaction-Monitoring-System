package com.frauddetection.common.security;

import java.util.UUID;

/**
 * Port used during JWT authentication conversion to verify that the token's user still exists and is enabled.
 */
@FunctionalInterface
public interface ActiveUserLookup {

    /**
     * Returns {@code true} if the user exists and is enabled, {@code false} if missing or disabled.
     */
    boolean isActive(UUID userId);
}
