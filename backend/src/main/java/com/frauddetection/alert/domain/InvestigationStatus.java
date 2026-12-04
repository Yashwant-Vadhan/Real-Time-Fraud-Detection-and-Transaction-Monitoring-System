package com.frauddetection.alert.domain;

/**
 * Lifecycle status of a fraud alert investigation (DESIGN §8.2).
 */
public enum InvestigationStatus {
    UNDER_INVESTIGATION,
    CONFIRMED_FRAUD,
    FALSE_POSITIVE
}
