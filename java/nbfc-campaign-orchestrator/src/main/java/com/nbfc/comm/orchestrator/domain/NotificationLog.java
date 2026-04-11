package com.nbfc.comm.orchestrator.domain;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * JPA entity persisted to the {@code notification_logs} table.
 *
 * <p>One row is written for every {@link NotificationEvent} that is produced to Kafka,
 * providing an auditable record of which customer received (or was skipped for) which
 * channel in a given campaign.
 */
@Entity
@Table(
    name = "notification_logs",
    indexes = {
        @Index(name = "idx_notif_log_campaign", columnList = "campaign_id"),
        @Index(name = "idx_notif_log_customer", columnList = "customer_id"),
        @Index(name = "idx_notif_log_status",   columnList = "status")
    }
)
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NotificationLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "campaign_id", nullable = false)
    private String campaignId;

    @Column(name = "customer_id", nullable = false)
    private String customerId;

    @Column(name = "loan_id")
    private String loanId;

    /** Channel for this log entry: sms, whatsapp, email, push. */
    @Column(name = "channel", nullable = false)
    private String channel;

    @Column(name = "touchpoint")
    private String touchpoint;

    @Column(name = "mobile")
    private String mobile;

    @Column(name = "email")
    private String email;

    /**
     * Processing status: SENT, SKIPPED_CONSENT, SKIPPED_DND, SKIPPED_DEDUP,
     * DELIVERED, FAILED.
     */
    @Column(name = "status", nullable = false)
    private String status;

    /** Message ID returned by the channel vendor after successful handoff. */
    @Column(name = "vendor_message_id")
    private String vendorMessageId;

    /** Number of dispatch attempts made by the downstream dispatcher. */
    @Column(name = "attempt_count")
    @Builder.Default
    private Integer attemptCount = 0;

    /** Mirrors the dry-run flag of the parent campaign. */
    @Column(name = "dry_run")
    @Builder.Default
    private Boolean dryRun = false;

    @Column(name = "sent_at")
    private LocalDateTime sentAt;

    @Column(name = "delivered_at")
    private LocalDateTime deliveredAt;

    @Column(name = "failed_reason", columnDefinition = "TEXT")
    private String failedReason;

    /** Raw vendor response payload stored as JSON. */
    @Column(name = "metadata", columnDefinition = "jsonb")
    private String metadata;
}
