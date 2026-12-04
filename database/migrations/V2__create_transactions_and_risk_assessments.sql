CREATE TABLE transactions (
    id uuid PRIMARY KEY,
    customer_id uuid NOT NULL REFERENCES customer_profiles(id),
    amount numeric(12,2) NOT NULL CONSTRAINT chk_transactions_amount CHECK (amount > 0),
    merchant_name varchar(120) NOT NULL,
    merchant_normalized varchar(120) NOT NULL,
    transaction_type varchar(10) NOT NULL CONSTRAINT chk_transactions_type CHECK (transaction_type IN ('UPI', 'CARD')),
    location varchar(100) NOT NULL,
    location_normalized varchar(100) NOT NULL,
    transaction_timestamp timestamptz NOT NULL,
    status varchar(10) NOT NULL CONSTRAINT chk_transactions_status CHECK (status IN ('APPROVED', 'FLAGGED', 'BLOCKED')),
    risk_score smallint NOT NULL CONSTRAINT chk_transactions_risk_score CHECK (risk_score BETWEEN 0 AND 100),
    risk_classification varchar(12) NOT NULL CONSTRAINT chk_transactions_risk_classification CHECK (risk_classification IN ('NORMAL', 'SUSPICIOUS', 'HIGH_RISK')),
    source varchar(20) NOT NULL CONSTRAINT chk_transactions_source CHECK (source IN ('MANUAL', 'AUTO_SIMULATION', 'FRAUD_SCENARIO')),
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX idx_txn_customer_ts ON transactions (customer_id, transaction_timestamp DESC);
CREATE INDEX idx_txn_customer_status_ts ON transactions (customer_id, status, transaction_timestamp DESC);
CREATE INDEX idx_txn_customer_merchant_ts ON transactions (customer_id, merchant_normalized, transaction_timestamp DESC);
CREATE INDEX idx_txn_ts ON transactions (transaction_timestamp DESC);
CREATE INDEX idx_txn_classification ON transactions (risk_classification);
CREATE INDEX idx_txn_status ON transactions (status);

CREATE TABLE risk_assessments (
    id uuid PRIMARY KEY,
    transaction_id uuid NOT NULL UNIQUE REFERENCES transactions(id),
    risk_score smallint NOT NULL CONSTRAINT chk_risk_assessments_risk_score CHECK (risk_score BETWEEN 0 AND 100),
    raw_score integer NOT NULL CONSTRAINT chk_risk_assessments_raw_score CHECK (raw_score >= 0),
    classification varchar(12) NOT NULL CONSTRAINT chk_risk_assessments_classification CHECK (classification IN ('NORMAL', 'SUSPICIOUS', 'HIGH_RISK')),
    triggered_rules jsonb NOT NULL DEFAULT '[]'::jsonb,
    explanation text NOT NULL,
    config_snapshot jsonb NOT NULL,
    assessed_at timestamptz NOT NULL
);
