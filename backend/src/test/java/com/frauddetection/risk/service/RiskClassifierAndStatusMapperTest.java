package com.frauddetection.risk.service;

import com.frauddetection.risk.domain.RiskClassification;
import com.frauddetection.risk.domain.ScreeningTransactionStatus;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RiskClassifierAndStatusMapperTest {

    private final RiskClassifier classifier = new RiskClassifier();
    private final TransactionStatusMapper statusMapper = new TransactionStatusMapper();

    @Test
    void classifiesDefaultBoundaryScoresAndCustomThresholds() {
        assertThat(classifier.classify(0, 30, 60)).isEqualTo(RiskClassification.NORMAL);
        assertThat(classifier.classify(29, 30, 60)).isEqualTo(RiskClassification.NORMAL);
        assertThat(classifier.classify(30, 30, 60)).isEqualTo(RiskClassification.SUSPICIOUS);
        assertThat(classifier.classify(59, 30, 60)).isEqualTo(RiskClassification.SUSPICIOUS);
        assertThat(classifier.classify(60, 30, 60)).isEqualTo(RiskClassification.HIGH_RISK);
        assertThat(classifier.classify(100, 30, 60)).isEqualTo(RiskClassification.HIGH_RISK);

        assertThat(classifier.classify(25, 20, 50)).isEqualTo(RiskClassification.SUSPICIOUS);
        assertThat(classifier.classify(50, 20, 50)).isEqualTo(RiskClassification.HIGH_RISK);
    }

    @Test
    void mapsEveryRiskClassificationToTransactionStatus() {
        assertThat(statusMapper.map(RiskClassification.NORMAL)).isEqualTo(ScreeningTransactionStatus.APPROVED);
        assertThat(statusMapper.map(RiskClassification.SUSPICIOUS)).isEqualTo(ScreeningTransactionStatus.FLAGGED);
        assertThat(statusMapper.map(RiskClassification.HIGH_RISK)).isEqualTo(ScreeningTransactionStatus.BLOCKED);
    }
}
