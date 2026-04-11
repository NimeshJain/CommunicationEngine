-- ============================================================
-- NBFC Communication Engine — Test / QA Supplemental Tables
-- File   : java/testing/test_tables.sql
-- Purpose: A/B test registry, helper queries for QA engineers
-- Run    : psql -U nbfc_user -d nbfc_campaigns -f test_tables.sql
-- ============================================================

\set ON_ERROR_STOP on
\echo '>>> Loading QA test tables and seed data...'

-- ============================================================
-- TABLE: ab_test_registry
-- Tracks A/B variant definitions and running delivery counters
-- for multi-variant channel / language experiments per campaign
-- ============================================================
CREATE TABLE IF NOT EXISTS ab_test_registry (
    id              BIGSERIAL       PRIMARY KEY,
    campaign_id     VARCHAR(50)     NOT NULL
                        REFERENCES campaigns(id) ON DELETE CASCADE,
    variant_name    VARCHAR(100)    NOT NULL,               -- e.g. 'CONTROL', 'VARIANT_A', 'VARIANT_B'
    channel         VARCHAR(20)     NOT NULL
                        CHECK (channel IN ('SMS','WHATSAPP','EMAIL','IVR','PUSH')),
    language        VARCHAR(50)     NOT NULL DEFAULT 'English',
    weight          INTEGER         NOT NULL DEFAULT 50
                        CHECK (weight > 0 AND weight <= 100),  -- traffic split % (all variants for a campaign must sum to 100)
    sent_count      INTEGER         NOT NULL DEFAULT 0,
    delivered_count INTEGER         NOT NULL DEFAULT 0,
    created_at      TIMESTAMP       NOT NULL DEFAULT NOW(),

    CONSTRAINT uq_ab_campaign_variant_channel_lang
        UNIQUE (campaign_id, variant_name, channel, language)
);

CREATE INDEX IF NOT EXISTS idx_ab_campaign_id   ON ab_test_registry (campaign_id);
CREATE INDEX IF NOT EXISTS idx_ab_variant_name  ON ab_test_registry (variant_name);
CREATE INDEX IF NOT EXISTS idx_ab_channel       ON ab_test_registry (channel);

\echo '>>> Table ab_test_registry created.'

-- ============================================================
-- SEED DATA: ab_test_registry
-- Example A/B test for campaign CAMP-DRY-001:
--   CONTROL  — SMS English   (40% traffic)
--   VARIANT_A — WhatsApp English (40% traffic)
--   VARIANT_B — WhatsApp Hindi   (20% traffic)
-- NOTE: campaign CAMP-DRY-001 must exist in campaigns table.
--       Insert it first if running this script standalone.
-- ============================================================

-- Ensure parent campaign exists for FK integrity during testing
INSERT INTO campaigns
    (id, name, touchpoint, channels, priority, language, dry_run, status, initiated_by)
VALUES
    ('CAMP-DRY-001',
     '[TEST] EMI Reminder A/B Pilot — Q2 2025',
     'EMI_REMINDER_3D',
     '["SMS","WHATSAPP"]'::jsonb,
     'medium',
     'English',
     true,
     'DRAFT',
     'qa-automation')
ON CONFLICT (id) DO NOTHING;

-- A/B variant rows
INSERT INTO ab_test_registry
    (campaign_id, variant_name, channel, language, weight, sent_count, delivered_count)
VALUES
    -- Control: SMS English — 40%
    ('CAMP-DRY-001', 'CONTROL',   'SMS',       'English', 40,  8500, 8120),

    -- Variant A: WhatsApp English — 40%
    ('CAMP-DRY-001', 'VARIANT_A', 'WHATSAPP',  'English', 40,  8500, 8350),

    -- Variant B: WhatsApp Hindi — 20%
    ('CAMP-DRY-001', 'VARIANT_B', 'WHATSAPP',  'Hindi',   20,  4000, 3870)

ON CONFLICT ON CONSTRAINT uq_ab_campaign_variant_channel_lang DO UPDATE
    SET sent_count      = EXCLUDED.sent_count,
        delivered_count = EXCLUDED.delivered_count;

-- Second example campaign for multi-campaign QA
INSERT INTO campaigns
    (id, name, touchpoint, channels, priority, language, dry_run, status, initiated_by)
VALUES
    ('CAMP-DRY-002',
     '[TEST] Pre-NPA Early Warning — SMS vs Email',
     'PRE_NPA_ALERT',
     '["SMS","EMAIL"]'::jsonb,
     'high',
     'English',
     true,
     'COMPLETED',
     'qa-automation')
ON CONFLICT (id) DO NOTHING;

INSERT INTO ab_test_registry
    (campaign_id, variant_name, channel, language, weight, sent_count, delivered_count)
VALUES
    ('CAMP-DRY-002', 'CONTROL',   'SMS',   'English', 50, 15000, 14320),
    ('CAMP-DRY-002', 'VARIANT_A', 'EMAIL', 'English', 50, 15000, 12950)

ON CONFLICT ON CONSTRAINT uq_ab_campaign_variant_channel_lang DO UPDATE
    SET sent_count      = EXCLUDED.sent_count,
        delivered_count = EXCLUDED.delivered_count;

\echo '>>> Seed data inserted into ab_test_registry (5 rows across 2 campaigns).'

-- ============================================================
-- QA HELPER QUERIES — leave as comments for analyst reference
-- ============================================================

-- ------------------------------------------------------------
-- Q1: Delivery rate per variant for a given campaign
-- ------------------------------------------------------------
-- SELECT
--     ab.campaign_id,
--     ab.variant_name,
--     ab.channel,
--     ab.language,
--     ab.weight                                               AS traffic_split_pct,
--     ab.sent_count,
--     ab.delivered_count,
--     CASE WHEN ab.sent_count > 0
--          THEN ROUND(ab.delivered_count::NUMERIC / ab.sent_count * 100, 2)
--          ELSE 0
--     END                                                     AS delivery_rate_pct
-- FROM ab_test_registry ab
-- WHERE ab.campaign_id = 'CAMP-DRY-001'
-- ORDER BY delivery_rate_pct DESC;

-- ------------------------------------------------------------
-- Q2: Best-performing variant per campaign (winner detection)
-- ------------------------------------------------------------
-- SELECT DISTINCT ON (campaign_id)
--     campaign_id,
--     variant_name,
--     channel,
--     language,
--     ROUND(delivered_count::NUMERIC / NULLIF(sent_count, 0) * 100, 2) AS delivery_rate_pct
-- FROM ab_test_registry
-- ORDER BY campaign_id,
--          ROUND(delivered_count::NUMERIC / NULLIF(sent_count, 0) * 100, 2) DESC;

-- ------------------------------------------------------------
-- Q3: All notification_logs for test seed customers
-- ------------------------------------------------------------
-- SELECT
--     nl.id,
--     nl.campaign_id,
--     nl.customer_id,
--     nl.channel,
--     nl.status,
--     nl.attempt_count,
--     nl.sent_at,
--     nl.delivered_at,
--     nl.failed_reason
-- FROM notification_logs nl
-- JOIN test_seed_customers tc ON tc.id = nl.customer_id
-- WHERE tc.role = 'tester'
-- ORDER BY nl.sent_at DESC;

-- ------------------------------------------------------------
-- Q4: Campaign delivery summary with A/B breakdown
-- ------------------------------------------------------------
-- SELECT
--     c.id                                                    AS campaign_id,
--     c.name                                                  AS campaign_name,
--     c.status,
--     c.dry_run,
--     ab.variant_name,
--     ab.channel,
--     ab.language,
--     ab.weight                                               AS split_pct,
--     ab.sent_count,
--     ab.delivered_count,
--     ROUND(ab.delivered_count::NUMERIC / NULLIF(ab.sent_count,0) * 100, 2) AS del_rate_pct
-- FROM campaigns c
-- JOIN ab_test_registry ab ON ab.campaign_id = c.id
-- ORDER BY c.created_at DESC, ab.variant_name;

-- ------------------------------------------------------------
-- Q5: Failed notifications eligible for retry (attempt < 3)
-- ------------------------------------------------------------
-- SELECT
--     nl.id,
--     nl.campaign_id,
--     nl.customer_id,
--     nl.channel,
--     nl.mobile,
--     nl.email,
--     nl.attempt_count,
--     nl.failed_reason,
--     nl.sent_at
-- FROM notification_logs nl
-- WHERE nl.status    = 'FAILED'
--   AND nl.attempt_count < 3
--   AND nl.dry_run   = false
-- ORDER BY nl.sent_at ASC
-- LIMIT 500;

-- ------------------------------------------------------------
-- Q6: Channel-wise throughput stats for a date range
-- ------------------------------------------------------------
-- SELECT
--     DATE_TRUNC('hour', sent_at)                             AS hour_bucket,
--     channel,
--     COUNT(*)                                                AS total_dispatched,
--     SUM(CASE WHEN status = 'DELIVERED' THEN 1 ELSE 0 END)  AS delivered,
--     SUM(CASE WHEN status = 'FAILED'    THEN 1 ELSE 0 END)  AS failed
-- FROM notification_logs
-- WHERE sent_at BETWEEN '2025-01-01 00:00:00' AND '2025-01-31 23:59:59'
--   AND dry_run = false
-- GROUP BY hour_bucket, channel
-- ORDER BY hour_bucket, channel;

-- ------------------------------------------------------------
-- Q7: DLT template audit — list all active templates by channel
-- ------------------------------------------------------------
-- SELECT
--     dt.touchpoint,
--     dt.channel,
--     dt.language,
--     dt.template_id,
--     dt.sender_id,
--     LENGTH(dt.template_body)                                AS body_char_count,
--     dt.is_active,
--     dt.created_at
-- FROM dlt_templates dt
-- WHERE dt.is_active = true
-- ORDER BY dt.touchpoint, dt.channel, dt.language;

-- ------------------------------------------------------------
-- Q8: Customers with DND_BLOCKED or OPT_OUT notifications
-- ------------------------------------------------------------
-- SELECT
--     nl.customer_id,
--     nl.mobile,
--     nl.email,
--     nl.channel,
--     nl.status,
--     nl.sent_at
-- FROM notification_logs nl
-- WHERE nl.status IN ('DND_BLOCKED', 'OPT_OUT')
-- ORDER BY nl.sent_at DESC
-- LIMIT 200;

\echo '>>> QA test_tables.sql loaded successfully.'
