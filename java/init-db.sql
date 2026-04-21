-- ============================================================
-- NBFC Communication Engine — PostgreSQL Initialization Script
-- Database : nbfc_campaigns
-- User     : nbfc_user
-- ============================================================
-- Run automatically via docker-entrypoint-initdb.d on first
-- container start, or manually:
--   psql -U nbfc_user -d nbfc_campaigns -f init-db.sql
-- ============================================================

\set ON_ERROR_STOP on
\echo '>>> Starting NBFC Communication Engine DB initialization...'

-- ============================================================
-- EXTENSIONS
-- ============================================================
CREATE EXTENSION IF NOT EXISTS "uuid-ossp";
CREATE EXTENSION IF NOT EXISTS "pg_trgm";   -- fast LIKE / ILIKE on indexed text columns

-- ============================================================
-- TABLE: campaigns
-- Core campaign metadata — one row per campaign launch
-- ============================================================
CREATE TABLE IF NOT EXISTS campaigns (
    id                  VARCHAR(50)     PRIMARY KEY,
    name                VARCHAR(255)    NOT NULL,
    touchpoint          VARCHAR(100)    NOT NULL,
    channels            JSONB           NOT NULL,                       -- e.g. ["SMS","WHATSAPP","EMAIL"]
    segment_filters     JSONB,                                          -- e.g. {"bucket":["NPA"],"minDpd":30}
    priority            VARCHAR(20)     NOT NULL DEFAULT 'medium'
                            CHECK (priority IN ('low','medium','high','critical')),
    language            VARCHAR(50)     NOT NULL DEFAULT 'English',
    sender_id           VARCHAR(50),
    throttle_per_hour   INTEGER         NOT NULL DEFAULT 50000
                            CHECK (throttle_per_hour > 0),
    retry_attempts      INTEGER         NOT NULL DEFAULT 3
                            CHECK (retry_attempts >= 0 AND retry_attempts <= 10),
    dry_run             BOOLEAN         NOT NULL DEFAULT false,
    status              VARCHAR(50)     NOT NULL DEFAULT 'DRAFT'
                            CHECK (status IN ('DRAFT','QUEUED','SEGMENT_RESOLVING','DISPATCHING','IN_PROGRESS','PAUSED','COMPLETED','FAILED','CANCELLED')),
    estimated_reach     INTEGER         NOT NULL DEFAULT 0,
    total_sent          INTEGER         NOT NULL DEFAULT 0,
    total_delivered     INTEGER         NOT NULL DEFAULT 0,
    total_failed        INTEGER         NOT NULL DEFAULT 0,
    initiated_by        VARCHAR(100),
    created_at          TIMESTAMP       NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMP       NOT NULL DEFAULT NOW()
);

-- Indexes for campaigns
CREATE INDEX IF NOT EXISTS idx_campaigns_status        ON campaigns (status);
CREATE INDEX IF NOT EXISTS idx_campaigns_touchpoint    ON campaigns (touchpoint);
CREATE INDEX IF NOT EXISTS idx_campaigns_initiated_by  ON campaigns (initiated_by);
CREATE INDEX IF NOT EXISTS idx_campaigns_created_at    ON campaigns (created_at DESC);
CREATE INDEX IF NOT EXISTS idx_campaigns_channels_gin  ON campaigns USING GIN (channels);

-- Auto-update updated_at trigger
CREATE OR REPLACE FUNCTION fn_set_updated_at()
RETURNS TRIGGER AS $$
BEGIN
    NEW.updated_at = NOW();
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS trg_campaigns_updated_at ON campaigns;
CREATE TRIGGER trg_campaigns_updated_at
    BEFORE UPDATE ON campaigns
    FOR EACH ROW EXECUTE FUNCTION fn_set_updated_at();

\echo '>>> Table campaigns created.'

-- ============================================================
-- TABLE: notification_logs
-- Per-customer, per-channel delivery record for each campaign
-- ============================================================
CREATE TABLE IF NOT EXISTS notification_logs (
    id                  BIGSERIAL       PRIMARY KEY,
    campaign_id         VARCHAR(50)     REFERENCES campaigns(id) ON DELETE SET NULL,
    customer_id         VARCHAR(50)     NOT NULL,
    loan_id             VARCHAR(50),
    channel             VARCHAR(20)     NOT NULL
                            CHECK (UPPER(channel) IN ('SMS','WHATSAPP','EMAIL','IVR','PUSH','INAPP')),
    touchpoint          VARCHAR(100)    NOT NULL,
    mobile              VARCHAR(20),
    email               VARCHAR(255),
    status              VARCHAR(50)     NOT NULL DEFAULT 'PENDING'
                            CHECK (status IN ('PENDING','SENT','DELIVERED','FAILED','SKIPPED','DND_BLOCKED','OPT_OUT','DRY_RUN','UNSUPPORTED_CHANNEL')),
    vendor_message_id   VARCHAR(255),
    attempt_count       INTEGER         NOT NULL DEFAULT 0,
    dry_run             BOOLEAN         NOT NULL DEFAULT false,
    sent_at             TIMESTAMP       NOT NULL DEFAULT NOW(),
    delivered_at        TIMESTAMP,
    failed_reason       TEXT,
    metadata            JSONB                                           -- vendor-specific response payload
);

-- Indexes for notification_logs — essential for dashboards and retries
CREATE INDEX IF NOT EXISTS idx_notif_campaign_id    ON notification_logs (campaign_id);
CREATE INDEX IF NOT EXISTS idx_notif_customer_id    ON notification_logs (customer_id);
CREATE INDEX IF NOT EXISTS idx_notif_status         ON notification_logs (status);
CREATE INDEX IF NOT EXISTS idx_notif_channel        ON notification_logs (channel);
CREATE INDEX IF NOT EXISTS idx_notif_touchpoint     ON notification_logs (touchpoint);
CREATE INDEX IF NOT EXISTS idx_notif_sent_at        ON notification_logs (sent_at DESC);
CREATE INDEX IF NOT EXISTS idx_notif_dry_run        ON notification_logs (dry_run) WHERE dry_run = true;

-- Composite index for retry worker queries
CREATE INDEX IF NOT EXISTS idx_notif_retry          ON notification_logs (status, attempt_count)
    WHERE status IN ('FAILED','PENDING');

\echo '>>> Table notification_logs created.'

-- ============================================================
-- TABLE: dlt_templates
-- DLT-registered SMS/WhatsApp templates (TRAI compliance)
-- ============================================================
CREATE TABLE IF NOT EXISTS dlt_templates (
    id              VARCHAR(50)     PRIMARY KEY,
    touchpoint      VARCHAR(100)    NOT NULL,
    channel         VARCHAR(20)     NOT NULL
                        CHECK (channel IN ('SMS','WHATSAPP','EMAIL','IVR','PUSH')),
    language        VARCHAR(50)     NOT NULL DEFAULT 'English',
    template_id     VARCHAR(100)    NOT NULL,
    template_body   TEXT,
    sender_id       VARCHAR(50),
    is_active       BOOLEAN         NOT NULL DEFAULT true,
    created_at      TIMESTAMP       NOT NULL DEFAULT NOW(),

    CONSTRAINT uq_dlt_touchpoint_channel_lang UNIQUE (touchpoint, channel, language)
);

CREATE INDEX IF NOT EXISTS idx_dlt_touchpoint   ON dlt_templates (touchpoint);
CREATE INDEX IF NOT EXISTS idx_dlt_channel      ON dlt_templates (channel);
CREATE INDEX IF NOT EXISTS idx_dlt_active       ON dlt_templates (is_active) WHERE is_active = true;

\echo '>>> Table dlt_templates created.'

-- ============================================================
-- TABLE: test_seed_customers
-- Testers and QA personas used for dry-run / sandbox campaigns
-- ============================================================
CREATE TABLE IF NOT EXISTS test_seed_customers (
    id              VARCHAR(50)     PRIMARY KEY,
    name            VARCHAR(255),
    mobile          VARCHAR(20),
    email           VARCHAR(255),
    role            VARCHAR(100),
    active_loan_id  VARCHAR(50),
    emi_amount      NUMERIC(12,2),
    branch_name     VARCHAR(100),
    added_at        TIMESTAMP       NOT NULL DEFAULT NOW(),
    is_active       BOOLEAN         NOT NULL DEFAULT true
);

CREATE INDEX IF NOT EXISTS idx_seed_role        ON test_seed_customers (role);
CREATE INDEX IF NOT EXISTS idx_seed_is_active   ON test_seed_customers (is_active) WHERE is_active = true;

\echo '>>> Table test_seed_customers created.'

-- ============================================================
-- SEED DATA: test_seed_customers
-- 5 QA personas for sandbox / dry-run testing
-- ============================================================
INSERT INTO test_seed_customers
    (id, name, mobile, email, role, active_loan_id, emi_amount, branch_name)
VALUES
    ('TST-CUST-001',
     'Amit Sharma',
     '9876543210',
     'amit.sharma.test@nbfc-qa.internal',
     'tester',
     'LN-TST-10001',
     5250.00,
     'Mumbai HQ'),

    ('TST-CUST-002',
     'Priya Desai',
     '9123456780',
     'priya.desai.test@nbfc-qa.internal',
     'tester',
     'LN-TST-10002',
     8750.50,
     'Mumbai HQ'),

    ('TST-CUST-003',
     'Ravi Kumar',
     '9988776655',
     'ravi.kumar.test@nbfc-qa.internal',
     'tester',
     'LN-TST-10003',
     12000.00,
     'Mumbai HQ'),

    ('TST-CUST-004',
     'Sneha Patil',
     '9871234560',
     'sneha.patil.test@nbfc-qa.internal',
     'tester',
     'LN-TST-10004',
     3500.75,
     'Mumbai HQ'),

    ('TST-CUST-005',
     'Vikram Joshi',
     '9765432109',
     'vikram.joshi.test@nbfc-qa.internal',
     'tester',
     'LN-TST-10005',
     15000.00,
     'Mumbai HQ')
ON CONFLICT (id) DO NOTHING;

\echo '>>> Seed data inserted into test_seed_customers (5 rows).'

-- ============================================================
-- SEED DATA: dlt_templates
-- EMI_REMINDER_3D — English + Hindi for SMS and WhatsApp
-- ============================================================

-- SMS — English
INSERT INTO dlt_templates
    (id, touchpoint, channel, language, template_id, template_body, sender_id)
VALUES
    ('DLT-EMI-SMS-EN',
     'EMI_REMINDER_3D',
     'SMS',
     'English',
     'DLT1234567890EN',
     'Dear {customerName}, your EMI of Rs.{emiAmount} for loan {loanId} is due on {dueDate}. Pls pay on time to avoid penalties. -NBFCCO',
     'NBFCCO')
ON CONFLICT ON CONSTRAINT uq_dlt_touchpoint_channel_lang DO UPDATE
    SET template_body = EXCLUDED.template_body,
        template_id   = EXCLUDED.template_id,
        sender_id     = EXCLUDED.sender_id;

-- SMS — Hindi
INSERT INTO dlt_templates
    (id, touchpoint, channel, language, template_id, template_body, sender_id)
VALUES
    ('DLT-EMI-SMS-HI',
     'EMI_REMINDER_3D',
     'SMS',
     'Hindi',
     'DLT1234567890HI',
     'प्रिय {customerName}, आपकी EMI रु.{emiAmount} ऋण {loanId} के लिए {dueDate} को देय है। समय पर भुगतान करें। -NBFCCO',
     'NBFCCO')
ON CONFLICT ON CONSTRAINT uq_dlt_touchpoint_channel_lang DO UPDATE
    SET template_body = EXCLUDED.template_body,
        template_id   = EXCLUDED.template_id,
        sender_id     = EXCLUDED.sender_id;

-- WhatsApp — English
INSERT INTO dlt_templates
    (id, touchpoint, channel, language, template_id, template_body, sender_id)
VALUES
    ('DLT-EMI-WA-EN',
     'EMI_REMINDER_3D',
     'WHATSAPP',
     'English',
     'WA_EMI_REMINDER_3D_EN',
     'Hello {{1}}, this is a reminder that your EMI of *Rs. {{2}}* for Loan ID {{3}} is due on *{{4}}*. Please ensure timely payment to maintain a healthy credit score. For queries call 1800-XXX-XXXX.',
     'NBFCWA')
ON CONFLICT ON CONSTRAINT uq_dlt_touchpoint_channel_lang DO UPDATE
    SET template_body = EXCLUDED.template_body,
        template_id   = EXCLUDED.template_id,
        sender_id     = EXCLUDED.sender_id;

-- WhatsApp — Hindi
INSERT INTO dlt_templates
    (id, touchpoint, channel, language, template_id, template_body, sender_id)
VALUES
    ('DLT-EMI-WA-HI',
     'EMI_REMINDER_3D',
     'WHATSAPP',
     'Hindi',
     'WA_EMI_REMINDER_3D_HI',
     'नमस्ते {{1}}, आपकी EMI *रु. {{2}}* लोन ID {{3}} के लिए *{{4}}* को देय है। कृपया समय पर भुगतान सुनिश्चित करें। प्रश्नों के लिए 1800-XXX-XXXX पर कॉल करें।',
     'NBFCWA')
ON CONFLICT ON CONSTRAINT uq_dlt_touchpoint_channel_lang DO UPDATE
    SET template_body = EXCLUDED.template_body,
        template_id   = EXCLUDED.template_id,
        sender_id     = EXCLUDED.sender_id;

\echo '>>> Seed DLT templates inserted (EMI_REMINDER_3D x SMS+WhatsApp x English+Hindi).'

-- ============================================================
-- VIEWS (optional, for dashboards)
-- ============================================================

CREATE OR REPLACE VIEW vw_campaign_summary AS
SELECT
    c.id                                                        AS campaign_id,
    c.name                                                      AS campaign_name,
    c.touchpoint,
    c.channels,
    c.status,
    c.priority,
    c.language,
    c.dry_run,
    c.estimated_reach,
    c.total_sent,
    c.total_delivered,
    c.total_failed,
    CASE WHEN c.total_sent > 0
         THEN ROUND(c.total_delivered::NUMERIC / c.total_sent * 100, 2)
         ELSE 0
    END                                                         AS delivery_rate_pct,
    c.initiated_by,
    c.created_at,
    c.updated_at
FROM campaigns c;

CREATE OR REPLACE VIEW vw_notification_channel_stats AS
SELECT
    n.campaign_id,
    n.channel,
    n.touchpoint,
    COUNT(*)                                                    AS total,
    SUM(CASE WHEN n.status = 'DELIVERED' THEN 1 ELSE 0 END)    AS delivered,
    SUM(CASE WHEN n.status = 'FAILED'    THEN 1 ELSE 0 END)    AS failed,
    SUM(CASE WHEN n.status = 'PENDING'   THEN 1 ELSE 0 END)    AS pending,
    SUM(CASE WHEN n.status = 'SKIPPED'   THEN 1 ELSE 0 END)    AS skipped,
    ROUND(AVG(n.attempt_count), 2)                              AS avg_attempts
FROM notification_logs n
GROUP BY n.campaign_id, n.channel, n.touchpoint;

\echo '>>> Views vw_campaign_summary and vw_notification_channel_stats created.'

-- ============================================================
-- TABLE: channel_configs
-- DB-backed channel configuration with AES-encrypted secrets
-- ============================================================
CREATE TABLE IF NOT EXISTS channel_configs (
    id          BIGSERIAL       PRIMARY KEY,
    channel     VARCHAR(50)     NOT NULL UNIQUE,    -- sms | whatsapp | email | ivr | datasource
    provider    VARCHAR(50),                        -- sinch | meta | smtp | api | mock | postgresql ...
    config_json TEXT            NOT NULL DEFAULT '{}', -- AES-256-GCM encrypted JSON blob
    is_active   BOOLEAN         NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ     NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMPTZ     NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_channel_configs_channel   ON channel_configs (channel);
CREATE INDEX IF NOT EXISTS idx_channel_configs_active    ON channel_configs (is_active) WHERE is_active = TRUE;

DROP TRIGGER IF EXISTS trg_channel_configs_updated_at ON channel_configs;
CREATE TRIGGER trg_channel_configs_updated_at
    BEFORE UPDATE ON channel_configs
    FOR EACH ROW EXECUTE FUNCTION fn_set_updated_at();

\echo '>>> Table channel_configs created.'

-- ============================================================
-- VIEW: vw_channel_analytics
-- Per-channel delivery stats across all campaigns
-- ============================================================
CREATE OR REPLACE VIEW vw_channel_analytics AS
SELECT
    n.channel,
    COUNT(*)                                                        AS total_sent,
    SUM(CASE WHEN n.status = 'DELIVERED' THEN 1 ELSE 0 END)        AS delivered,
    SUM(CASE WHEN n.status = 'FAILED'    THEN 1 ELSE 0 END)        AS failed,
    SUM(CASE WHEN n.status IN ('SKIPPED','DND_BLOCKED','OPT_OUT') THEN 1 ELSE 0 END) AS skipped,
    ROUND(
        SUM(CASE WHEN n.status = 'DELIVERED' THEN 1 ELSE 0 END)::NUMERIC
        / NULLIF(COUNT(*), 0) * 100, 2
    )                                                               AS delivery_rate_pct,
    ROUND(AVG(
        EXTRACT(EPOCH FROM (n.delivered_at - n.sent_at)) * 1000
    )::NUMERIC, 0)                                                  AS avg_delivery_ms
FROM notification_logs n
WHERE n.dry_run = FALSE
GROUP BY n.channel;

\echo '>>> View vw_channel_analytics created.'
\echo '>>> NBFC Communication Engine DB initialization complete.'
