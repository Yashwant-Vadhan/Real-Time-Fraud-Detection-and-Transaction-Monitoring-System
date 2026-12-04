package com.frauddetection.simulation.service;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;

class SimulationPropertiesTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(PropsTestConfig.class);

    @Test
    void bindsDesignSection7Defaults() {
        runner.run(ctx -> {
            assertThat(ctx).hasNotFailed();
            SimulationProperties props = ctx.getBean(SimulationProperties.class);
            assertThat(props.getMaxAutoCount()).isEqualTo(50);
            assertThat(props.getDefaultCount()).isEqualTo(10);
            assertThat(props.getMinIntervalSeconds()).isEqualTo(1);
            assertThat(props.getMaxIntervalSeconds()).isEqualTo(60);
            assertThat(props.getDefaultIntervalSeconds()).isEqualTo(5);
            assertThat(props.getMaxConcurrentRuns()).isEqualTo(20);
            assertThat(props.getMaxScenarioTransactions()).isEqualTo(12);
            assertThat(props.getMaxSimulatedPerCustomer()).isEqualTo(1000);
        });
    }

    @Test
    void failsStartupWhenDefaultCountExceedsMaxAutoCount() {
        runner.withPropertyValues("app.simulation.default-count=100", "app.simulation.max-auto-count=50")
                .run(ctx -> {
                    assertThat(ctx).hasFailed();
                    assertThat(ctx.getStartupFailure())
                            .hasRootCauseInstanceOf(IllegalStateException.class)
                            .hasStackTraceContaining("default-count");
                });
    }

    @Test
    void failsStartupWhenMinIntervalExceedsMaxInterval() {
        runner.withPropertyValues("app.simulation.min-interval-seconds=20", "app.simulation.max-interval-seconds=10")
                .run(ctx -> {
                    assertThat(ctx).hasFailed();
                    assertThat(ctx.getStartupFailure())
                            .hasRootCauseInstanceOf(IllegalStateException.class)
                            .hasStackTraceContaining("min-interval-seconds");
                });
    }

    @Configuration
    @EnableConfigurationProperties(SimulationProperties.class)
    static class PropsTestConfig {
    }
}
