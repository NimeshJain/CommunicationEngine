package com.nbfc.comm.router.domain;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * JPA entity persisted to the {@code notification_logs} table in PostgreSQL.
 *
 * <p>Schema is managed externally (DDL-auto=none); the table must exist before
 * the service starts.  A compatible DDL is:
 * <pre>{@code
 * CREATE TABLE notification_logs (
 *     id               BIGSERIAL PRIMARY KEY,
 *     campaign_id      VARCHAR(128),
 *     customer_id      VARCHAR(128),
 *     loan_id          VARCHAR(128),
 *     channel          VARCHAR(32),
 *     touchpoint       VARCHAR(128),
 *     mobile           VARCHAR(20),
 *     email            VARCHAR(256),
 *     status           VARCHAR(32),
 *     vendor_message_id VARCHAR(256),
 *     attempt_count    INT DEFAULT 0,
 *     dry_run          BOOLEAN DEFAULT FALSE,
 *     sent_at          TIMESTAMP
 * );
 * CREATE INDEX idx_nl_campaign_id ON notification_logs(campaign_id);
 * CREATE INDEX idx_nl_vendor_msg  ON notification_logs(vendor_message_id);
 * }</pre>
 */
@Entity
@Table(name = "notification_logs",
        indexes = {
                @Index(name = "idx_nl_campaign_id", columnList = "campaign_id"),
                @Index(name = "idx_nl_vendor_msg",  columnList = "vendor_message_id")
        })
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NotificationLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "campaign_id", length = 128)
    private String campaignId;

    @Column(name = "customer_id", length = 128)
    private String customerId;

    @Column(name = "loan_id", length = 128)
    private String loanId;

    /** Delivery channel: {@code sms} or {@code whatsapp}. */
    @Column(name = "channel", length = 32)
    private String channel;

    @Column(name = "touchpoint", length = 128)
    private String touchpoint;

    @Column(name = "mobile", length = 20)
    private String mobile;

    @Column(name = "email", length = 256)
    private String email;

    /**
     * Delivery status lifecycle:
     * SENT → DELIVERED | FAILED | UNDELIVERED
     */
    @Column(name = "status", length = 32)
    private String status;

    /** Vendor-assigned message or batch identifier (used for DLR correlation). */
    @Column(name = "vendor_message_id", length = 256)
    private String vendorMessageId;

    /** Number of dispatch attempts made for this notification. */
    @Column(name = "attempt_count")
    private int attemptCount;

    /** Whether this was a dry-run (no actual message sent to vendor). */
    @Column(name = "dry_run")
    private boolean dryRun;

    /** Timestamp when the notification was successfully dispatched to the vendor. */
    @Column(name = "sent_at")
    private LocalDateTime sentAt;

    /** Timestamp when the vendor confirmed delivery (from DLR callback). */
    @Column(name = "delivered_at")
    private LocalDateTime deliveredAt;

    /** Reason string when status is FAILED. */
    @Column(name = "failed_reason", columnDefinition = "TEXT")
    private String failedReason;

    /** Raw vendor response payload stored as JSON string. */
    @Column(name = "metadata", columnDefinition = "jsonb")
    private String metadata;
}
