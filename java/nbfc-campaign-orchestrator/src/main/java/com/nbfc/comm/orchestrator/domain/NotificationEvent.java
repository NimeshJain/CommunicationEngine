package com.nbfc.comm.orchestrator.domain;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Map;

/**
 * Kafka event published to the {@code comm.notification.outbound} topic.
 *
 * <p>Each event represents a single notification to be dispatched to one customer
 * via one channel.  The downstream notification dispatcher service consumes this
 * topic and calls the appropriate channel vendor (SMS gateway, WhatsApp BSP, etc.).
 *
 * <p>The message key in Kafka is set to {@code customerId} to ensure ordering of
 * events for the same customer within a partition.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NotificationEvent {

    /** The campaign that originated this event. */
    @JsonProperty("campaign_id")
    private String campaignId;

    /** Unique customer identifier from the CRM / loan system. */
    @JsonProperty("customer_id")
    private String customerId;

    /** Active loan account identifier associated with this communication. */
    @JsonProperty("loan_id")
    private String loanId;

    /** Business touchpoint, e.g. EMI_REMINDER_3D. */
    @JsonProperty("touchpoint")
    private String touchpoint;

    /**
     * Channel for this specific event: {@code sms}, {@code whatsapp},
     * {@code email}, {@code push}.
     */
    @JsonProperty("channel")
    private String channel;

    /** Recipient mobile number in E.164 format, e.g. +919876543210. */
    @JsonProperty("mobile")
    private String mobile;

    /** Recipient email address (null when channel is sms / whatsapp / push). */
    @JsonProperty("email")
    private String email;

    /** BCP-47 language tag used to select the correct template variant. */
    @JsonProperty("language")
    private String language;

    /**
     * Template identifier registered in the template registry service.
     * Constructed as {@code touchpoint + "_" + channel + "_" + language}.
     */
    @JsonProperty("template_id")
    private String templateId;

    /**
     * Key-value pairs injected into the template placeholders.
     * Keys correspond to template variable names, values are customer-specific strings.
     */
    @JsonProperty("personalization_data")
    private Map<String, String> personalizationData;

    /**
     * When {@code true} the dispatcher must log the event but must NOT call the
     * downstream vendor API.
     */
    @JsonProperty("dry_run")
    private Boolean dryRun;

    /** Inherited priority from the parent campaign: HIGH, MEDIUM, LOW. */
    @JsonProperty("priority")
    private String priority;

    /** Number of re-send attempts the dispatcher is allowed to make on failure. */
    @JsonProperty("retry_attempts")
    private Integer retryAttempts;

    /** UTC epoch timestamp at which this event was produced. */
    @JsonProperty("event_timestamp")
    private Instant eventTimestamp;
}
