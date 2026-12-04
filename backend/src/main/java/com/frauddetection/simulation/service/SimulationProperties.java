package com.frauddetection.simulation.service;

import jakarta.annotation.PostConstruct;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Simulation limits bound from {@code app.simulation.*} (DESIGN §7.1).
 */
@Validated
@ConfigurationProperties(prefix = "app.simulation")
public class SimulationProperties {

    @Min(1)
    private int maxAutoCount = 50;

    @Min(1)
    private int defaultCount = 10;

    @Min(1)
    private int minIntervalSeconds = 1;

    @Min(1)
    private int maxIntervalSeconds = 60;

    @Min(1)
    private int defaultIntervalSeconds = 5;

    @Min(1)
    private int maxConcurrentRuns = 20;

    @Min(1)
    private int maxScenarioTransactions = 12;

    @Min(1)
    private int maxSimulatedPerCustomer = 1000;

    private Long randomSeed;

    @PostConstruct
    void validateBounds() {
        if (defaultCount > maxAutoCount) {
            throw new IllegalStateException(
                    "app.simulation.default-count (" + defaultCount + ") must not exceed max-auto-count (" + maxAutoCount + ").");
        }
        if (minIntervalSeconds > maxIntervalSeconds) {
            throw new IllegalStateException(
                    "app.simulation.min-interval-seconds (" + minIntervalSeconds + ") must not exceed max-interval-seconds (" + maxIntervalSeconds + ").");
        }
        if (defaultIntervalSeconds < minIntervalSeconds || defaultIntervalSeconds > maxIntervalSeconds) {
            throw new IllegalStateException(
                    "app.simulation.default-interval-seconds (" + defaultIntervalSeconds + ") must be between "
                            + minIntervalSeconds + " and " + maxIntervalSeconds + ".");
        }
    }

    public int getMaxAutoCount() {
        return maxAutoCount;
    }

    public void setMaxAutoCount(int maxAutoCount) {
        this.maxAutoCount = maxAutoCount;
    }

    public int getDefaultCount() {
        return defaultCount;
    }

    public void setDefaultCount(int defaultCount) {
        this.defaultCount = defaultCount;
    }

    public int getMinIntervalSeconds() {
        return minIntervalSeconds;
    }

    public void setMinIntervalSeconds(int minIntervalSeconds) {
        this.minIntervalSeconds = minIntervalSeconds;
    }

    public int getMaxIntervalSeconds() {
        return maxIntervalSeconds;
    }

    public void setMaxIntervalSeconds(int maxIntervalSeconds) {
        this.maxIntervalSeconds = maxIntervalSeconds;
    }

    public int getDefaultIntervalSeconds() {
        return defaultIntervalSeconds;
    }

    public void setDefaultIntervalSeconds(int defaultIntervalSeconds) {
        this.defaultIntervalSeconds = defaultIntervalSeconds;
    }

    public int getMaxConcurrentRuns() {
        return maxConcurrentRuns;
    }

    public void setMaxConcurrentRuns(int maxConcurrentRuns) {
        this.maxConcurrentRuns = maxConcurrentRuns;
    }

    public int getMaxScenarioTransactions() {
        return maxScenarioTransactions;
    }

    public void setMaxScenarioTransactions(int maxScenarioTransactions) {
        this.maxScenarioTransactions = maxScenarioTransactions;
    }

    public int getMaxSimulatedPerCustomer() {
        return maxSimulatedPerCustomer;
    }

    public void setMaxSimulatedPerCustomer(int maxSimulatedPerCustomer) {
        this.maxSimulatedPerCustomer = maxSimulatedPerCustomer;
    }

    public Long getRandomSeed() {
        return randomSeed;
    }

    public void setRandomSeed(Long randomSeed) {
        this.randomSeed = randomSeed;
    }
}
