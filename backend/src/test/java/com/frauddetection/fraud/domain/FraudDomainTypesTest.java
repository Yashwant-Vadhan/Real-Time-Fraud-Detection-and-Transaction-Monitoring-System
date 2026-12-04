package com.frauddetection.fraud.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FraudDomainTypesTest {

    @Test
    void ruleCodePreservesDesignEvaluationOrder() {
        assertThat(List.of(RuleCode.values())).containsExactly(
                RuleCode.HIGH_VALUE,
                RuleCode.REPEATED_TXN,
                RuleCode.UNUSUAL_SPENDING,
                RuleCode.UNUSUAL_LOCATION,
                RuleCode.HIGH_FREQUENCY);
    }

    @Test
    void configSnapshotAndRuleResultAreImmutable() {
        Map<String, Object> params = new HashMap<>();
        params.put("absoluteLimit", new BigDecimal("50000.00"));
        ConfigSnapshot.RuleConfigEntry entry = new ConfigSnapshot.RuleConfigEntry(
                RuleCode.HIGH_VALUE, true, 30, params);
        ConfigSnapshot snapshot = new ConfigSnapshot(Map.of(RuleCode.HIGH_VALUE, entry), 30, 60);

        assertThat(snapshot.rule(RuleCode.HIGH_VALUE)).isEqualTo(entry);
        assertThatThrownBy(() -> snapshot.rule(RuleCode.REPEATED_TXN))
                .isInstanceOf(IllegalStateException.class);

        Map<String, Object> evidence = new HashMap<>();
        evidence.put("amount", "75000.00");
        RuleResult result = new RuleResult(RuleCode.HIGH_VALUE, true, "reason", "summary", evidence);
        assertThatThrownBy(() -> result.evidence().put("extra", "1"))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void fraudPackageDoesNotImportTransactionModule() throws Exception {
        Path fraudRoot = Path.of("src/main/java/com/frauddetection/fraud");
        try (Stream<Path> files = Files.walk(fraudRoot)) {
            List<Path> javaFiles = files.filter(p -> p.toString().endsWith(".java")).toList();
            assertThat(javaFiles).isNotEmpty();
            for (Path file : javaFiles) {
                String content = Files.readString(file);
                assertThat(content)
                        .as("File %s must not import transaction module", file)
                        .doesNotContain("com.frauddetection.transaction");
            }
        }
        CandidateTransaction tx = new CandidateTransaction(
                UUID.randomUUID(), new BigDecimal("100.00"), "Shop", "shop", "UPI",
                "Chennai", "chennai", Instant.parse("2026-12-04T10:00:00Z"));
        assertThat(tx.merchantNormalized()).isEqualTo("shop");
    }
}
