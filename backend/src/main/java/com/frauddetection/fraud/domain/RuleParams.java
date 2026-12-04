package com.frauddetection.fraud.domain;

import java.math.BigDecimal;

public final class RuleParams {

    private RuleParams() {
    }

    public record HighValueParams(
            BigDecimal absoluteLimit,
            BigDecimal customerMaxFactor,
            int minHistoryCount,
            int historyWindowDays
    ) {
    }

    public record RepeatedTxnParams(
            int repeatCount,
            int windowSeconds,
            BigDecimal amountTolerancePercent
    ) {
    }

    public record UnusualSpendingParams(
            BigDecimal deviationMultiplier,
            int minHistoryCount,
            int baselineWindowDays,
            int baselineMaxSamples,
            BigDecimal fallbackThreshold
    ) {
    }

    public record UnusualLocationParams(
            int lookbackDays
    ) {
    }

    public record HighFrequencyParams(
            int maxTransactions,
            int windowSeconds
    ) {
    }
}
