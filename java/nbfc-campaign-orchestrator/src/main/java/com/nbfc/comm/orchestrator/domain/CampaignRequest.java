package com.nbfc.comm.orchestrator.domain;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Inbound REST payload for campaign creation.
 *
 * <p>All field names follow the snake_case convention defined in the API contract.
 * Nested objects are modelled as static inner classes to keep the payload structure
 * self-contained and easy to validate.
 *
 * <p>Example JSON:
 * <pre>{@code
 * {
 *   "touchpoint": "EMI_REMINDER_3D",
 *   "channels": ["sms", "whatsapp"],
 *   "segment_filters": {
 *     "product_type": "HOME_LOAN",
 *     "loan_status": "ACTIVE",
 *     "dpd_bucket": "1-30",
 *     "geography": "SOUTH",
 *     "branch": "BLR_001",
 *     "risk_grade": "B",
 *     "loan_amount": "500000-1000000",
 *     "customer_type": "INDIVIDUAL"
 *   },
 *   "execution": {
 *     "send_time": "2024-03-15T09:00:00",
 *     "priority": "HIGH",
 *     "throttle_per_hour": 5000,
 *     "retry_attempts": 2,
 *     "retry_interval_minutes": 30,
 *     "expiry_hours": 24
 *   },
 *   "content": {
 *     "language": "en",
 *     "personalization_enabled": true,
 *     "sender_id": "NBFCIN"
 *   },
 *   "meta": {
 *     "campaign_id": "CAMP-2024-001",
 *     "campaign_name": "March EMI Reminder",
 *     "dry_run": false,
 *     "initiated_by": "ops-team"
 *   }
 * }
 * }</pre>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CampaignRequest {

    /** Identifies the communication trigger, e.g. EMI_REMINDER_3D, LOAN_OVERDUE_7D. */
    @JsonProperty("touchpoint")
    private String touchpoint;

    /** Ordered list of channels to attempt, e.g. ["sms", "whatsapp", "email"]. */
    @JsonProperty("channels")
    private List<String> channels;

    /** Customer segment criteria — all fields are optional; omitted fields are ignored. */
    @JsonProperty("segment_filters")
    private SegmentFilters segmentFilters;

    /** Execution / delivery configuration. */
    @JsonProperty("execution")
    private Execution execution;

    /** Content and template configuration. */
    @JsonProperty("content")
    private Content content;

    /** Campaign-level metadata. */
    @JsonProperty("meta")
    private Meta meta;

    // -----------------------------------------------------------------------
    // Nested static classes
    // -----------------------------------------------------------------------

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SegmentFilters {

        @JsonProperty("product_type")
        private String productType;

        @JsonProperty("loan_status")
        private String loanStatus;

        /** DPD bucket, e.g. "0", "1-30", "31-60", "61-90", "90+". */
        @JsonProperty("dpd_bucket")
        private String dpdBucket;

        /** Geographic zone: NORTH, SOUTH, EAST, WEST, ALL. */
        @JsonProperty("geography")
        private String geography;

        /** Branch code, e.g. BLR_001. */
        @JsonProperty("branch")
        private String branch;

        /** Internal risk grading: A, B, C, D. */
        @JsonProperty("risk_grade")
        private String riskGrade;

        /** Loan amount range as a string, e.g. "100000-500000". */
        @JsonProperty("loan_amount")
        private String loanAmount;

        /** Customer type: INDIVIDUAL, SME, CORPORATE. */
        @JsonProperty("customer_type")
        private String customerType;

        /**
         * Capture any non-predefined eligibility criteria for dynamic schema mapping.
         */
        @com.fasterxml.jackson.annotation.JsonIgnore
        private final java.util.Map<String, String> dynamicFilters = new java.util.HashMap<>();

        @com.fasterxml.jackson.annotation.JsonAnySetter
        public void addDynamicFilter(String key, String value) {
            if (value != null) {
                dynamicFilters.put(key, value);
            }
        }

        public java.util.Map<String, String> getDynamicFilters() {
            return dynamicFilters;
        }
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Execution {

        /** ISO-8601 datetime string for scheduled dispatch; null = send immediately. */
        @JsonProperty("send_time")
        private String sendTime;

        /** Dispatch priority: HIGH, MEDIUM, LOW. */
        @JsonProperty("priority")
        private String priority;

        /** Maximum notifications dispatched per hour across all channels. */
        @JsonProperty("throttle_per_hour")
        private Integer throttlePerHour;

        /** Number of re-send attempts on failure before giving up. */
        @JsonProperty("retry_attempts")
        private Integer retryAttempts;

        /** Gap in minutes between successive retry attempts. */
        @JsonProperty("retry_interval_minutes")
        private Integer retryIntervalMinutes;

        /** Hours after which the campaign expires and unsent messages are discarded. */
        @JsonProperty("expiry_hours")
        private Integer expiryHours;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Content {

        /** BCP-47 language tag, e.g. "en", "hi", "ta". */
        @JsonProperty("language")
        private String language;

        /** Whether to substitute customer-specific variables in the template. */
        @JsonProperty("personalization_enabled")
        private Boolean personalizationEnabled;

        /** Sender / header ID registered with the channel vendor. */
        @JsonProperty("sender_id")
        private String senderId;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Meta {

        /** Client-supplied idempotency key; auto-generated if absent. */
        @JsonProperty("campaign_id")
        private String campaignId;

        /** Human-readable name for dashboards and reports. */
        @JsonProperty("campaign_name")
        private String campaignName;

        /** When true the campaign runs in simulation mode without real dispatches. */
        @JsonProperty("dry_run")
        private Boolean dryRun;

        /** Identity of the user or service triggering this campaign. */
        @JsonProperty("initiated_by")
        private String initiatedBy;
    }
}
