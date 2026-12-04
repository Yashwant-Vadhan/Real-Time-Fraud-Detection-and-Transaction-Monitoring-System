package com.frauddetection.fraud.repository;

import com.frauddetection.fraud.domain.RiskClassificationConfig;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RiskClassificationConfigRepository extends JpaRepository<RiskClassificationConfig, Short> {
}
