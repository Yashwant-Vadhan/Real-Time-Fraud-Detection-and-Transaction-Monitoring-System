CREATE TABLE fraud_alerts (
    id uuid PRIMARY KEY,
    transaction_id uuid NOT NULL UNIQUE REFERENCES transactions(id),
    customer_id uuid NOT NULL REFERENCES customer_profiles(id),
    risk_assessment_id uuid NOT NULL REFERENCES risk_assessments(id),
    risk_score smallint NOT NULL CONSTRAINT chk_fraud_alerts_risk_score CHECK (risk_score BETWEEN 0 AND 100),
    risk_classification varchar(12) NOT NULL CONSTRAINT chk_fraud_alerts_classification CHECK (
        risk_classification IN ('SUSPICIOUS', 'HIGH_RISK')
    ),
    severity varchar(10) NOT NULL CONSTRAINT chk_fraud_alerts_severity CHECK (severity IN ('STANDARD', 'URGENT')),
    investigation_status varchar(20) NOT NULL DEFAULT 'UNDER_INVESTIGATION' CONSTRAINT chk_fraud_alerts_status CHECK (
        investigation_status IN ('UNDER_INVESTIGATION', 'CONFIRMED_FRAUD', 'FALSE_POSITIVE')
    ),
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL
);

CREATE INDEX idx_fraud_alerts_status_created ON fraud_alerts (investigation_status, created_at DESC);
CREATE INDEX idx_fraud_alerts_customer_created ON fraud_alerts (customer_id, created_at DESC);
CREATE INDEX idx_fraud_alerts_created ON fraud_alerts (created_at DESC);

CREATE TABLE fraud_cases (
    id uuid PRIMARY KEY,
    case_number bigint GENERATED ALWAYS AS IDENTITY UNIQUE,
    alert_id uuid NOT NULL UNIQUE REFERENCES fraud_alerts(id),
    transaction_id uuid NOT NULL REFERENCES transactions(id),
    customer_id uuid NOT NULL REFERENCES customer_profiles(id),
    status varchar(20) NOT NULL CONSTRAINT chk_fraud_cases_status CHECK (
        status IN ('UNDER_INVESTIGATION', 'CONFIRMED_FRAUD', 'FALSE_POSITIVE')
    ),
    final_findings text NOT NULL,
    decided_by uuid NOT NULL REFERENCES users(id),
    decided_at timestamptz NOT NULL,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL
);

CREATE INDEX idx_fraud_cases_status_decided ON fraud_cases (status, decided_at DESC);

CREATE TABLE investigation_notes (
    id uuid PRIMARY KEY,
    alert_id uuid NOT NULL REFERENCES fraud_alerts(id),
    author_id uuid NOT NULL REFERENCES users(id),
    note text NOT NULL CONSTRAINT chk_investigation_notes_length CHECK (char_length(note) BETWEEN 1 AND 2000),
    created_at timestamptz NOT NULL
);

CREATE INDEX idx_investigation_notes_alert_created ON investigation_notes (alert_id, created_at);

CREATE TABLE investigation_status_history (
    id uuid PRIMARY KEY,
    alert_id uuid NOT NULL REFERENCES fraud_alerts(id),
    from_status varchar(20) NULL CONSTRAINT chk_inv_history_from_status CHECK (
        from_status IS NULL OR from_status IN ('UNDER_INVESTIGATION', 'CONFIRMED_FRAUD', 'FALSE_POSITIVE')
    ),
    to_status varchar(20) NOT NULL CONSTRAINT chk_inv_history_to_status CHECK (
        to_status IN ('UNDER_INVESTIGATION', 'CONFIRMED_FRAUD', 'FALSE_POSITIVE')
    ),
    changed_by uuid NULL REFERENCES users(id),
    comment text NULL,
    changed_at timestamptz NOT NULL
);

CREATE INDEX idx_investigation_history_alert_changed ON investigation_status_history (alert_id, changed_at);

CREATE TABLE notifications (
    id uuid PRIMARY KEY,
    customer_id uuid NOT NULL REFERENCES customer_profiles(id),
    alert_id uuid NOT NULL REFERENCES fraud_alerts(id),
    transaction_id uuid NOT NULL REFERENCES transactions(id),
    type varchar(30) NOT NULL CONSTRAINT chk_notifications_type CHECK (
        type IN ('ALERT_SUSPICIOUS', 'ALERT_HIGH_RISK')
    ),
    title varchar(150) NOT NULL,
    message varchar(500) NOT NULL,
    is_read boolean NOT NULL DEFAULT false,
    created_at timestamptz NOT NULL,
    read_at timestamptz NULL
);

CREATE INDEX idx_notifications_customer_read_created ON notifications (customer_id, is_read, created_at DESC);
