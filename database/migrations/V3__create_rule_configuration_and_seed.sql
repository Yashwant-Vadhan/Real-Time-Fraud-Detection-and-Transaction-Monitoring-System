CREATE TABLE fraud_rule_configurations (
    rule_code varchar(40) PRIMARY KEY CONSTRAINT chk_fraud_rule_code CHECK (
        rule_code IN ('HIGH_VALUE', 'REPEATED_TXN', 'UNUSUAL_SPENDING', 'UNUSUAL_LOCATION', 'HIGH_FREQUENCY')
    ),
    enabled boolean NOT NULL DEFAULT true,
    weight smallint NOT NULL CONSTRAINT chk_fraud_rule_weight CHECK (weight BETWEEN 0 AND 100),
    params jsonb NOT NULL,
    version bigint NOT NULL DEFAULT 0,
    updated_by uuid NULL REFERENCES users(id),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE risk_classification_config (
    id smallint PRIMARY KEY CONSTRAINT chk_risk_class_id CHECK (id = 1),
    suspicious_min smallint NOT NULL,
    high_risk_min smallint NOT NULL,
    version bigint NOT NULL DEFAULT 0,
    updated_by uuid NULL REFERENCES users(id),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT chk_risk_class_thresholds CHECK (
        1 <= suspicious_min AND suspicious_min < high_risk_min AND high_risk_min <= 100
    )
);

INSERT INTO fraud_rule_configurations (rule_code, enabled, weight, params) VALUES
    ('HIGH_VALUE', true, 30, '{"absoluteLimit":50000.00,"customerMaxFactor":1.5,"minHistoryCount":5,"historyWindowDays":90}'::jsonb),
    ('REPEATED_TXN', true, 25, '{"repeatCount":3,"windowSeconds":300,"amountTolerancePercent":0.0}'::jsonb),
    ('UNUSUAL_SPENDING', true, 20, '{"deviationMultiplier":3.0,"minHistoryCount":5,"baselineWindowDays":90,"baselineMaxSamples":100,"fallbackThreshold":20000.00}'::jsonb),
    ('UNUSUAL_LOCATION', true, 15, '{"lookbackDays":180}'::jsonb),
    ('HIGH_FREQUENCY', true, 10, '{"maxTransactions":5,"windowSeconds":600}'::jsonb);

INSERT INTO risk_classification_config (id, suspicious_min, high_risk_min) VALUES (1, 30, 60);
