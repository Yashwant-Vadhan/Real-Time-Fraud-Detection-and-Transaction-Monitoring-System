package com.frauddetection.common.security;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;

class JwtPropertiesTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(TestPropsConfig.class);

    @Test
    void failsStartupWhenSecretIsMissing() {
        contextRunner.run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure())
                    .hasRootCauseInstanceOf(IllegalStateException.class)
                    .hasStackTraceContaining("APP_JWT_SECRET");
        });
    }

    @Test
    void failsStartupWhenSecretIsShorterThan32Bytes() {
        contextRunner
                .withPropertyValues("app.jwt.secret=short-secret-under-32-bytes")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure())
                            .hasRootCauseInstanceOf(IllegalStateException.class)
                            .hasStackTraceContaining("at least 32 bytes");
                });
    }

    @Test
    void startsWhenSecretIsAtLeast32Bytes() {
        contextRunner
                .withPropertyValues("app.jwt.secret=0123456789abcdef0123456789abcdef")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBean(JwtProperties.class).getExpiryMinutes()).isEqualTo(60);
                });
    }

    @Configuration
    @EnableConfigurationProperties(JwtProperties.class)
    static class TestPropsConfig {
    }
}
