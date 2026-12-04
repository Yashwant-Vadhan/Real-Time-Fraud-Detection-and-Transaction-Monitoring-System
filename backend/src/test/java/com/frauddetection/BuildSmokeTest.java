package com.frauddetection;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class BuildSmokeTest {

    @Test
    void applicationClassIsPresent() {
        assertThat(FraudDetectionApplication.class).isNotNull();
    }
}
