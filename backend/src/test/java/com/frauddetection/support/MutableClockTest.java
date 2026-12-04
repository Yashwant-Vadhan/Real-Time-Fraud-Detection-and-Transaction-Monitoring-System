package com.frauddetection.support;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class MutableClockTest {

    @Test
    void advancesSetsAndResetsDeterministicallyInUtc() {
        MutableClock clock = new MutableClock();
        assertThat(clock.getZone()).isEqualTo(ZoneOffset.UTC);
        assertThat(clock.instant()).isEqualTo(MutableClock.DEFAULT_INSTANT);

        clock.advanceSeconds(45);
        assertThat(clock.instant()).isEqualTo(MutableClock.DEFAULT_INSTANT.plusSeconds(45));

        clock.advanceMinutes(10);
        clock.advanceDays(1);
        assertThat(clock.instant())
                .isEqualTo(MutableClock.DEFAULT_INSTANT.plus(Duration.ofDays(1).plusMinutes(10).plusSeconds(45)));

        Instant custom = Instant.parse("2026-12-10T12:30:00Z");
        clock.setInstant(custom);
        assertThat(clock.instant()).isEqualTo(custom);

        Clock istView = clock.withZone(ZoneId.of("Asia/Kolkata"));
        assertThat(istView.getZone()).isEqualTo(ZoneId.of("Asia/Kolkata"));
        assertThat(istView.instant()).isEqualTo(custom);

        clock.reset();
        assertThat(clock.instant()).isEqualTo(MutableClock.DEFAULT_INSTANT);
        assertThat(istView.instant()).isEqualTo(MutableClock.DEFAULT_INSTANT);
    }
}
