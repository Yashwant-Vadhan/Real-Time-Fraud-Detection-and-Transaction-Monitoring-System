package com.frauddetection.alert.domain;

/**
 * Alert severity derived from risk classification at alert creation (DESIGN §8.1).
 */
public enum AlertSeverity {
    STANDARD,
    URGENT
}
