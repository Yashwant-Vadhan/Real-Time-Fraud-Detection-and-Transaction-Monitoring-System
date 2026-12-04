package com.frauddetection.investigation.dto;

import java.util.UUID;

public record CustomerPanelView(
        UUID id,
        String name,
        String email,
        String registeredLocation,
        long totalTransactions
) {
}
