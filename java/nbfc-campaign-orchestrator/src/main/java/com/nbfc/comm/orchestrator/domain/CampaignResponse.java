package com.nbfc.comm.orchestrator.domain;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Outbound REST response returned after a campaign is accepted (HTTP 202) or fetched.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CampaignResponse {

    /** Unique identifier of the campaign that was created or queried. */
    @JsonProperty("campaign_id")
    private String campaignId;

    /** Current lifecycle status of the campaign. */
    @JsonProperty("status")
    private String status;

    /** Human-readable message describing the outcome of the request. */
    @JsonProperty("message")
    private String message;

    /**
     * Approximate number of customers that will receive at least one notification.
     * Computed at accept time from the segment size estimate.
     */
    @JsonProperty("estimated_reach")
    private Integer estimatedReach;

    /** ISO-8601 string representation of the campaign creation timestamp. */
    @JsonProperty("created_at")
    private String createdAt;
}
