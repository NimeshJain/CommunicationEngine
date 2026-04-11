package com.nbfc.comm.orchestrator.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import java.util.Map;

/**
 * Request/response DTOs for the test harness endpoints.
 * All 6 test modes share these models.
 */
public class TestDTOs {

    // ─── Request DTOs ────────────────────────────────────────────────────────

    public static class DryRunRequest {
        @JsonProperty("touchpoint") public String touchpoint;
        @JsonProperty("channels")   public List<String> channels;
        @JsonProperty("language")   public String language = "English";
        @JsonProperty("dry_run")    public boolean dryRun = true;
    }

    public static class SeedListRequest {
        @JsonProperty("touchpoint") public String touchpoint;
        @JsonProperty("channels")   public List<String> channels;
        @JsonProperty("mobiles")    public List<String> mobiles;   // team's own phone numbers
        @JsonProperty("language")   public String language = "English";
        @JsonProperty("dry_run")    public boolean dryRun = false;
    }

    public static class SamplePctRequest {
        @JsonProperty("touchpoint")       public String touchpoint;
        @JsonProperty("channels")         public List<String> channels;
        @JsonProperty("sample_pct")       public double samplePct = 0.1;  // 0.1 = 0.1%
        @JsonProperty("segment_filters")  public Map<String, String> segmentFilters;
        @JsonProperty("language")         public String language = "English";
        @JsonProperty("dry_run")          public boolean dryRun = false;
    }

    public static class SampleNRequest {
        @JsonProperty("touchpoint")      public String touchpoint;
        @JsonProperty("channels")        public List<String> channels;
        @JsonProperty("sample_n")        public int sampleN = 100;
        @JsonProperty("segment_filters") public Map<String, String> segmentFilters;
        @JsonProperty("language")        public String language = "English";
        @JsonProperty("dry_run")         public boolean dryRun = false;
    }

    public static class AbTestRequest {
        @JsonProperty("touchpoint") public String touchpoint;
        @JsonProperty("variants")   public List<AbVariant> variants;
        @JsonProperty("sample_n")   public int sampleN = 1000;

        public static class AbVariant {
            @JsonProperty("name")     public String name;
            @JsonProperty("channel")  public String channel;
            @JsonProperty("language") public String language;
            @JsonProperty("weight")   public int weight = 50;  // percentage
        }
    }

    public static class RegionPilotRequest {
        @JsonProperty("touchpoint")   public String touchpoint;
        @JsonProperty("channels")     public List<String> channels;
        @JsonProperty("branch_code")  public String branchCode;
        @JsonProperty("geography")    public String geography;
        @JsonProperty("language")     public String language = "English";
        @JsonProperty("dry_run")      public boolean dryRun = false;
    }

    // ─── Response DTOs ───────────────────────────────────────────────────────

    public static class TestRunResponse {
        @JsonProperty("mode")             public String mode;
        @JsonProperty("campaign_id")      public String campaignId;
        @JsonProperty("status")           public String status;
        @JsonProperty("estimated_reach")  public int estimatedReach;
        @JsonProperty("dry_run")          public boolean dryRun;
        @JsonProperty("message")          public String message;
        @JsonProperty("pass_gate")        public PassGate passGate;

        public static class PassGate {
            @JsonProperty("delivery_rate_threshold") public double deliveryRateThreshold = 92.0;
            @JsonProperty("dlq_threshold_pct")       public double dlqThresholdPct = 1.0;
            @JsonProperty("note") public String note = "Monitor Kafka lag + DLQ rate before full rollout";
        }
    }
}
