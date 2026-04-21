package com.nbfc.comm.orchestrator.domain;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

/**
 * JPA entity persisted to the {@code campaigns} table in PostgreSQL.
 *
 * <p>The {@code channelsJson} and {@code segmentFiltersJson} columns are stored as
 * native PostgreSQL {@code jsonb} so that the DB can index and query the JSON payload
 * without deserialising it on the Java side at write time.
 */
@Entity
@Table(name = "campaigns")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Campaign {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private String id;

    @Column(name = "name", nullable = false)
    private String name;

    /** Business touchpoint identifier, e.g. EMI_REMINDER_3D. */
    @Column(name = "touchpoint", nullable = false)
    private String touchpoint;

    /**
     * JSON array of channel names, e.g. {@code ["sms","whatsapp"]}.
     * Stored as PostgreSQL {@code jsonb}.
     * {@code @JdbcTypeCode(SqlTypes.JSON)} instructs Hibernate 6 to bind this field
     * using the JSON JDBC type so PostgreSQL accepts it for the jsonb column.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "channels", columnDefinition = "jsonb")
    private String channelsJson;

    /**
     * JSON object with segment filter key-value pairs.
     * Stored as PostgreSQL {@code jsonb}.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "segment_filters", columnDefinition = "jsonb")
    private String segmentFiltersJson;

    /** Dispatch priority: HIGH, MEDIUM, LOW. */
    @Column(name = "priority")
    private String priority;

    /** Content language, e.g. "en", "hi". */
    @Column(name = "language")
    private String language;

    /** Sender / header ID used by the downstream channel vendor. */
    @Column(name = "sender_id")
    private String senderId;

    /** Maximum number of notifications dispatched per hour (throttle). */
    @Column(name = "throttle_per_hour")
    private Integer throttlePerHour;

    /** Number of retry attempts allowed per failed notification. */
    @Column(name = "retry_attempts")
    private Integer retryAttempts;

    /** Estimated number of customers in the target segment. */
    @Column(name = "estimated_reach")
    private Integer estimatedReach;

    /** Running count of successfully sent notifications. */
    @Column(name = "total_sent")
    @Builder.Default
    private Integer totalSent = 0;

    /** Running count of confirmed-delivered notifications. */
    @Column(name = "total_delivered")
    @Builder.Default
    private Integer totalDelivered = 0;

    /** Running count of failed notifications. */
    @Column(name = "total_failed")
    @Builder.Default
    private Integer totalFailed = 0;

    /**
     * When {@code true} the campaign runs in simulation mode — events are generated
     * and logged but NOT pushed to Kafka.
     */
    @Column(name = "dry_run")
    @Builder.Default
    private Boolean dryRun = false;

    /**
     * Current lifecycle status stored as a plain string so the column stays readable
     * without requiring a DB-side enum type.
     *
     * @see CampaignStatus
     */
    @Column(name = "status", nullable = false)
    @Builder.Default
    private String status = CampaignStatus.DRAFT.name();

    /** User or system that triggered this campaign. */
    @Column(name = "initiated_by")
    private String initiatedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
}
