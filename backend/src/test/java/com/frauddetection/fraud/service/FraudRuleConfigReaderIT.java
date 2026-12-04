package com.frauddetection.fraud.service;

import com.frauddetection.fraud.domain.ConfigSnapshot;
import com.frauddetection.fraud.domain.RuleCode;
import com.frauddetection.fraud.domain.RuleParams;
import com.frauddetection.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FraudRuleConfigReaderIT extends AbstractIntegrationTest {

    @Autowired
    private FraudRuleConfigReader configReader;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void readsSeededPrdAppendixASnapshotAndSerializesToDesignShape() throws Exception {
        ConfigSnapshot snapshot = configReader.readSnapshot();

        assertThat(snapshot.suspiciousMin()).isEqualTo(30);
        assertThat(snapshot.highRiskMin()).isEqualTo(60);
        assertThat(snapshot.rules()).hasSize(5);

        RuleParams.HighValueParams hv = FraudRuleConfigReader.toHighValueParams(snapshot.rule(RuleCode.HIGH_VALUE));
        assertThat(hv.absoluteLimit()).isEqualByComparingTo(new BigDecimal("50000.00"));
        assertThat(hv.customerMaxFactor()).isEqualByComparingTo(new BigDecimal("1.5"));
        assertThat(hv.minHistoryCount()).isEqualTo(5);
        assertThat(hv.historyWindowDays()).isEqualTo(90);

        RuleParams.RepeatedTxnParams rt = FraudRuleConfigReader.toRepeatedTxnParams(snapshot.rule(RuleCode.REPEATED_TXN));
        assertThat(rt.repeatCount()).isEqualTo(3);
        assertThat(rt.windowSeconds()).isEqualTo(300);

        RuleParams.UnusualSpendingParams us = FraudRuleConfigReader.toUnusualSpendingParams(snapshot.rule(RuleCode.UNUSUAL_SPENDING));
        assertThat(us.fallbackThreshold()).isEqualByComparingTo(new BigDecimal("20000.00"));
        assertThat(us.baselineMaxSamples()).isEqualTo(100);

        RuleParams.UnusualLocationParams ul = FraudRuleConfigReader.toUnusualLocationParams(snapshot.rule(RuleCode.UNUSUAL_LOCATION));
        assertThat(ul.lookbackDays()).isEqualTo(180);

        RuleParams.HighFrequencyParams hf = FraudRuleConfigReader.toHighFrequencyParams(snapshot.rule(RuleCode.HIGH_FREQUENCY));
        assertThat(hf.maxTransactions()).isEqualTo(5);
        assertThat(hf.windowSeconds()).isEqualTo(600);

        assertThatThrownBy(() -> snapshot.rules().put(RuleCode.HIGH_VALUE, snapshot.rule(RuleCode.HIGH_VALUE)))
                .isInstanceOf(UnsupportedOperationException.class);

        JsonNode json = objectMapper.readTree(objectMapper.writeValueAsString(snapshot));
        assertThat(json.path("thresholds").path("suspiciousMin").asInt()).isEqualTo(30);
        assertThat(json.path("thresholds").path("highRiskMin").asInt()).isEqualTo(60);
        assertThat(json.path("rules").path("HIGH_VALUE").path("weight").asInt()).isEqualTo(30);
        assertThat(json.path("rules").path("HIGH_VALUE").path("enabled").asBoolean()).isTrue();
    }
}
