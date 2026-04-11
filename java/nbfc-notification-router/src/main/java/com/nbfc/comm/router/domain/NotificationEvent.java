package com.nbfc.comm.router.domain;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Map;

/**
 * Represents a notification event consumed from {@code comm.notification.outbound}.
 * Field names match the snake_case keys published by the Orchestrator service.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class NotificationEvent {

    @JsonProperty("campaign_id")
    private String campaignId;

    @JsonProperty("customer_id")
    private String customerId;

    @JsonProperty("loan_id")
    private String loanId;

    @JsonProperty("touchpoint")
    private String touchpoint;

    /** Delivery channel: {@code sms} or {@code whatsapp}. */
    @JsonProperty("channel")
    private String channel;

    @JsonProperty("mobile")
    private String mobile;

    @JsonProperty("email")
    private String email;

    @JsonProperty("language")
    private String language;

    @JsonProperty("template_id")
    private String templateId;

    @JsonProperty("personalization_data")
    private Map<String, String> personalizationData;

    @JsonProperty("dry_run")
    private boolean dryRun;

    @JsonProperty("priority")
    private String priority;

    @JsonProperty("retry_attempts")
    private int retryAttempts;

    @JsonProperty("event_timestamp")
    private Instant eventTimestamp;

    @JsonProperty("event_id")
    private String eventId;
}
