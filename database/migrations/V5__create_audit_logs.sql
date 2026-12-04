CREATE TABLE audit_logs (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    actor_user_id uuid NULL REFERENCES users(id),
    actor_email varchar(254) NULL,
    actor_role varchar(20) NULL,
    action varchar(60) NOT NULL,
    entity_type varchar(40) NULL,
    entity_id varchar(64) NULL,
    details jsonb NULL,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX idx_audit_logs_created ON audit_logs (created_at DESC);
CREATE INDEX idx_audit_logs_actor_created ON audit_logs (actor_user_id, created_at DESC);
CREATE INDEX idx_audit_logs_action_created ON audit_logs (action, created_at DESC);
