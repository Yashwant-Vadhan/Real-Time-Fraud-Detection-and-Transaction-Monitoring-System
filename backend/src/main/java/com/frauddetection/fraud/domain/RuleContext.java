package com.frauddetection.fraud.domain;

import java.time.Instant;
import java.util.Objects;

public record RuleContext(
        CandidateTransaction tx,
        CustomerSnapshot customer,
        ConfigSnapshot config,
        TransactionHistoryPort history,
        Instant now
) {
    public RuleContext {
        Objects.requireNonNull(tx, "tx must not be null");
        Objects.requireNonNull(customer, "customer must not be null");
        Objects.requireNonNull(config, "config must not be null");
        Objects.requireNonNull(history, "history must not be null");
        Objects.requireNonNull(now, "now must not be null");
    }
}
