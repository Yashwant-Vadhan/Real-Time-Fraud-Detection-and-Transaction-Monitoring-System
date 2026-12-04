package com.frauddetection.support;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Deterministic UTC {@link Clock} test double that can be set, advanced, or reset in tests.
 */
public class MutableClock extends Clock {

    public static final Instant DEFAULT_INSTANT = Instant.parse("2026-12-04T09:00:00Z");

    private final AtomicReference<Instant> currentInstant;
    private final ZoneId zone;

    public MutableClock() {
        this(DEFAULT_INSTANT, ZoneOffset.UTC);
    }

    public MutableClock(Instant initialInstant) {
        this(initialInstant, ZoneOffset.UTC);
    }

    private MutableClock(Instant initialInstant, ZoneId zone) {
        this.currentInstant = new AtomicReference<>(Objects.requireNonNull(initialInstant, "initialInstant"));
        this.zone = Objects.requireNonNull(zone, "zone");
    }

    private MutableClock(AtomicReference<Instant> sharedInstant, ZoneId zone) {
        this.currentInstant = sharedInstant;
        this.zone = Objects.requireNonNull(zone, "zone");
    }

    @Override
    public ZoneId getZone() {
        return zone;
    }

    @Override
    public Clock withZone(ZoneId targetZone) {
        if (zone.equals(targetZone)) {
            return this;
        }
        return new MutableClock(currentInstant, targetZone);
    }

    @Override
    public Instant instant() {
        return currentInstant.get();
    }

    /** Sets the clock to an exact UTC instant. */
    public void setInstant(Instant instant) {
        currentInstant.set(Objects.requireNonNull(instant, "instant"));
    }

    /** Advances the clock forward by the given duration and returns the new instant. */
    public Instant advance(Duration duration) {
        Objects.requireNonNull(duration, "duration");
        return currentInstant.updateAndGet(now -> now.plus(duration));
    }

    /** Advances the clock forward by the given number of seconds. */
    public Instant advanceSeconds(long seconds) {
        return advance(Duration.ofSeconds(seconds));
    }

    /** Advances the clock forward by the given number of minutes. */
    public Instant advanceMinutes(long minutes) {
        return advance(Duration.ofMinutes(minutes));
    }

    /** Advances the clock forward by the given number of days. */
    public Instant advanceDays(long days) {
        return advance(Duration.ofDays(days));
    }

    /** Resets the clock back to {@link #DEFAULT_INSTANT}. */
    public void reset() {
        currentInstant.set(DEFAULT_INSTANT);
    }
}
