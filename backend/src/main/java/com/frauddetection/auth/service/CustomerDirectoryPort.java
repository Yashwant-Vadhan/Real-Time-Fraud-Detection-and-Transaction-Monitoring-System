package com.frauddetection.auth.service;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Port declared by {@code auth} and implemented by {@code customer} to keep {@code auth} free of
 * direct dependencies on {@code customer} (TECH_RULES §3.2 rule 9).
 */
public interface CustomerDirectoryPort {

    /** Returns the customer profile id for {@code userId}, if present. */
    Optional<UUID> findCustomerIdByUserId(UUID userId);

    /** Creates the customer profile for a newly registered {@code CUSTOMER} user. */
    UUID createProfile(UUID userId, String registeredLocation, Instant now);
}
