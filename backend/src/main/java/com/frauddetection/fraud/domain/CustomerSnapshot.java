package com.frauddetection.fraud.domain;

import java.util.Objects;
import java.util.UUID;

public record CustomerSnapshot(
        UUID customerId,
        String registeredLocation,
        String registeredLocationNormalized
) {
    public CustomerSnapshot {
        Objects.requireNonNull(customerId, "customerId must not be null");
        Objects.requireNonNull(registeredLocation, "registeredLocation must not be null");
        Objects.requireNonNull(registeredLocationNormalized, "registeredLocationNormalized must not be null");
    }
}
