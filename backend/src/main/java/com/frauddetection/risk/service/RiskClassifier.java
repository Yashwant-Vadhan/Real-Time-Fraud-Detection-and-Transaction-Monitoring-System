package com.frauddetection.risk.service;

import com.frauddetection.fraud.domain.ConfigSnapshot;
import com.frauddetection.risk.domain.RiskClassification;
import org.springframework.stereotype.Component;

/**
 * Maps a risk score (0..100) to {@link RiskClassification} using configurable thresholds (DESIGN §6.7).
 */
@Component
public class RiskClassifier {

    /**
     * Classifies {@code riskScore} against {@code config} thresholds.
     */
    public RiskClassification classify(int riskScore, ConfigSnapshot config) {
        return classify(riskScore, config.suspiciousMin(), config.highRiskMin());
    }

    /**
     * Classifies {@code riskScore} against explicit {@code suspiciousMin} and {@code highRiskMin} thresholds.
     */
    public RiskClassification classify(int riskScore, int suspiciousMin, int highRiskMin) {
        if (riskScore < suspiciousMin) {
            return RiskClassification.NORMAL;
        }
        if (riskScore < highRiskMin) {
            return RiskClassification.SUSPICIOUS;
        }
        return RiskClassification.HIGH_RISK;
    }
}
