package com.nbfc.comm.orchestrator.domain;

/**
 * Lifecycle states for a campaign.
 *
 * <pre>
 *  DRAFT  →  QUEUED  →  IN_PROGRESS  →  COMPLETED
 *                    ↘              ↘
 *                    FAILED         PAUSED → IN_PROGRESS
 * </pre>
 */
public enum CampaignStatus {

    /** Campaign saved but not yet submitted for processing. */
    DRAFT,

    /** Campaign submitted and waiting for async fan-out to begin. */
    QUEUED,

    /** Resolving the customer segment from the data store. */
    SEGMENT_RESOLVING,

    /** Segment resolved; Kafka messages are actively being enqueued. */
    DISPATCHING,

    /** Fan-out actively in progress — Kafka messages are being enqueued. */
    IN_PROGRESS,

    /** All eligible customers have been processed and events pushed to Kafka. */
    COMPLETED,

    /** Campaign processing failed due to an unrecoverable error. */
    FAILED,

    /** Campaign execution has been paused manually; can be resumed. */
    PAUSED
}
