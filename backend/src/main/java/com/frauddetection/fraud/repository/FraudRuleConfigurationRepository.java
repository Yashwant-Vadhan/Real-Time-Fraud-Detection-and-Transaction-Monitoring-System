package com.frauddetection.fraud.repository;

import com.frauddetection.fraud.domain.FraudRuleConfiguration;
import com.frauddetection.fraud.domain.RuleCode;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FraudRuleConfigurationRepository extends JpaRepository<FraudRuleConfiguration, RuleCode> {
}
