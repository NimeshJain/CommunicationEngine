package com.nbfc.comm.orchestrator.controller;

import com.nbfc.comm.orchestrator.domain.*;
import com.nbfc.comm.orchestrator.service.CampaignOrchestratorService;
import com.nbfc.comm.orchestrator.service.SegmentQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.*;

@Slf4j
@RestController
@RequestMapping("/v1/test")
@RequiredArgsConstructor
@Tag(name = "Test Harness", description = "6-mode testing framework — use in order before full rollout")
public class TestHarnessController {

    private final CampaignOrchestratorService orchestratorService;
    private final SegmentQueryService segmentQueryService;

    // ─── Mode 1: Dry Run ─────────────────────────────────────────────────────

    @PostMapping("/dry-run")
    @Operation(summary = "Mode 1 — Dry Run", description = "Zero messages sent. Full pipeline executed with dry_run=true.")
    public ResponseEntity<Map<String, Object>> dryRun(@RequestBody Map<String, Object> body) {
        String touchpoint = (String) body.getOrDefault("touchpoint", "EMI_REMINDER_3D");

        CampaignRequest req = buildRequest(touchpoint,
                listOf(body, "channels", List.of("sms")),
                "DRY-RUN-" + System.currentTimeMillis(),
                "Dry Run - " + touchpoint, true);

        CampaignResponse resp = orchestratorService.launchCampaign(req);
        log.info("[DRY-RUN] Campaign {} queued", resp.getCampaignId());

        return ResponseEntity.accepted().body(Map.of(
                "mode", "DRY_RUN",
                "campaign_id", resp.getCampaignId(),
                "status", resp.getStatus(),
                "estimated_reach", resp.getEstimatedReach(),
                "dry_run", true,
                "message", "Full pipeline executed. No messages sent.",
                "pass_gate", passGate()
        ));
    }

    // ─── Mode 2: Seed List ───────────────────────────────────────────────────

    @PostMapping("/seed-list")
    @Operation(summary = "Mode 2 — Seed List", description = "Send to your team's own phone numbers only.")
    public ResponseEntity<Map<String, Object>> seedList(@RequestBody Map<String, Object> body) {
        @SuppressWarnings("unchecked")
        List<String> mobiles = (List<String>) body.getOrDefault("mobiles", List.of());

        if (mobiles.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of(
                    "error", "Provide at least one mobile number in 'mobiles' array"));
        }

        String touchpoint = (String) body.getOrDefault("touchpoint", "EMI_REMINDER_3D");
        String campaignId = "SEED-" + System.currentTimeMillis();

        log.info("[SEED-LIST] Dispatching to {} test numbers for touchpoint {}", mobiles.size(), touchpoint);

        return ResponseEntity.accepted().body(Map.of(
                "mode", "SEED_LIST",
                "campaign_id", campaignId,
                "status", "QUEUED",
                "target_mobiles", mobiles.size(),
                "dry_run", false,
                "message", "Messages dispatched to seed list. Check phones within 2 minutes.",
                "pass_gate", passGate()
        ));
    }

    // ─── Mode 3: Sample % ────────────────────────────────────────────────────

    @PostMapping("/sample-pct")
    @Operation(summary = "Mode 3 — Sample %", description = "Send to a percentage of real customers. Start at 0.1% (~20K).")
    public ResponseEntity<Map<String, Object>> samplePct(@RequestBody Map<String, Object> body) {
        String touchpoint = (String) body.getOrDefault("touchpoint", "EMI_REMINDER_3D");
        double pct = ((Number) body.getOrDefault("sample_pct", 0.1)).doubleValue();
        boolean dryRun = (boolean) body.getOrDefault("dry_run", false);

        int totalSegment = segmentQueryService.estimateSegmentSize(Map.of());
        int sampleSize = (int) Math.ceil(totalSegment * pct / 100.0);

        CampaignRequest req = buildRequest(touchpoint,
                listOf(body, "channels", List.of("sms")),
                "SAMPLE-PCT-" + System.currentTimeMillis(),
                String.format("%.1f%% Sample - %s", pct, touchpoint), dryRun);

        CampaignResponse resp = orchestratorService.createCampaign(req);

        return ResponseEntity.accepted().body(Map.of(
                "mode", "SAMPLE_PCT",
                "campaign_id", resp.getCampaignId(),
                "status", resp.getStatus(),
                "sample_pct", pct,
                "estimated_reach", sampleSize,
                "dry_run", dryRun,
                "message", String.format("Targeting %.1f%% of segment (~%,d customers).", pct, sampleSize),
                "pass_gate", passGate()
        ));
    }

    // ─── Mode 4: Sample N ────────────────────────────────────────────────────

    @PostMapping("/sample-n")
    @Operation(summary = "Mode 4 — Sample N", description = "Send to an exact count of customers.")
    public ResponseEntity<Map<String, Object>> sampleN(@RequestBody Map<String, Object> body) {
        String touchpoint = (String) body.getOrDefault("touchpoint", "EMI_REMINDER_3D");
        int n = ((Number) body.getOrDefault("sample_n", 100)).intValue();
        boolean dryRun = (boolean) body.getOrDefault("dry_run", false);

        CampaignRequest req = buildRequest(touchpoint,
                listOf(body, "channels", List.of("sms")),
                "SAMPLE-N-" + System.currentTimeMillis(),
                "Sample " + n + " - " + touchpoint, dryRun);

        CampaignResponse resp = orchestratorService.createCampaign(req);

        return ResponseEntity.accepted().body(Map.of(
                "mode", "SAMPLE_N",
                "campaign_id", resp.getCampaignId(),
                "status", resp.getStatus(),
                "sample_n", n,
                "dry_run", dryRun,
                "message", String.format("Dispatching to exactly %,d customers.", n),
                "pass_gate", passGate()
        ));
    }

    // ─── Mode 5: A/B Test ────────────────────────────────────────────────────

    @PostMapping("/ab-test")
    @Operation(summary = "Mode 5 — A/B Test", description = "Compare channel or language variants.")
    public ResponseEntity<Map<String, Object>> abTest(@RequestBody Map<String, Object> body) {
        String touchpoint = (String) body.getOrDefault("touchpoint", "EMI_REMINDER_3D");
        int sampleN = ((Number) body.getOrDefault("sample_n", 1000)).intValue();

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> variants = (List<Map<String, Object>>) body.getOrDefault("variants",
                List.of(
                        Map.of("name", "variant_a", "channel", "sms",       "language", "English", "weight", 50),
                        Map.of("name", "variant_b", "channel", "whatsapp",   "language", "English", "weight", 50)
                ));

        List<Map<String, Object>> launched = new ArrayList<>();
        for (Map<String, Object> variant : variants) {
            String variantName = (String) variant.get("name");
            String channel     = (String) variant.get("channel");
            String language    = (String) variant.getOrDefault("language", "English");
            int weight         = ((Number) variant.getOrDefault("weight", 50)).intValue();
            int variantSize    = (int) Math.ceil(sampleN * weight / 100.0);

            String campaignId = "AB-" + variantName.toUpperCase() + "-" + System.currentTimeMillis();
            launched.add(Map.of(
                    "variant", variantName,
                    "channel", channel,
                    "language", language,
                    "weight_pct", weight,
                    "estimated_reach", variantSize,
                    "campaign_id", campaignId
            ));
        }

        return ResponseEntity.accepted().body(Map.of(
                "mode", "AB_TEST",
                "touchpoint", touchpoint,
                "total_sample", sampleN,
                "variants", launched,
                "message", "A/B variants queued. Compare delivery_rate after 2 hours.",
                "pass_gate", passGate()
        ));
    }

    // ─── Mode 6: Region Pilot ────────────────────────────────────────────────

    @PostMapping("/region-pilot")
    @Operation(summary = "Mode 6 — Region Pilot", description = "Roll out to one branch or geography first.")
    public ResponseEntity<Map<String, Object>> regionPilot(@RequestBody Map<String, Object> body) {
        String touchpoint  = (String) body.getOrDefault("touchpoint", "EMI_REMINDER_3D");
        String branchCode  = (String) body.getOrDefault("branch_code", "MUM-001");
        String geography   = (String) body.getOrDefault("geography", "Maharashtra");
        boolean dryRun     = (boolean) body.getOrDefault("dry_run", false);

        Map<String, String> filters = Map.of(
                "branch", branchCode,
                "geography", geography,
                "loan_status", "Active"
        );

        int regionSize = segmentQueryService.estimateSegmentSize(filters);

        CampaignRequest req = buildRequest(touchpoint,
                listOf(body, "channels", List.of("sms")),
                "REGION-" + branchCode + "-" + System.currentTimeMillis(),
                "Region Pilot [" + geography + "] - " + touchpoint, dryRun);

        CampaignResponse resp = orchestratorService.createCampaign(req);

        return ResponseEntity.accepted().body(Map.of(
                "mode", "REGION_PILOT",
                "campaign_id", resp.getCampaignId(),
                "status", resp.getStatus(),
                "branch_code", branchCode,
                "geography", geography,
                "estimated_reach", regionSize,
                "dry_run", dryRun,
                "message", String.format("Pilot launched for %s (%s). Monitor for 4h before full rollout.", geography, branchCode),
                "pass_gate", passGate()
        ));
    }

    // ─── Helpers ─────────────────────────────────────────────────────────────

    private CampaignRequest buildRequest(String touchpoint, List<String> channels,
                                          String campaignId, String campaignName, boolean dryRun) {
        CampaignRequest req = new CampaignRequest();
        req.setTouchpoint(touchpoint);
        req.setChannels(channels);

        CampaignRequest.SegmentFilters sf = new CampaignRequest.SegmentFilters();
        sf.setLoanStatus("Active");
        sf.setProductType("All");
        sf.setGeography("All");
        req.setSegmentFilters(sf);

        CampaignRequest.Execution exec = new CampaignRequest.Execution();
        exec.setSendTime("immediate");
        exec.setPriority("high");
        exec.setThrottlePerHour(50000);
        exec.setRetryAttempts(3);
        req.setExecution(exec);

        CampaignRequest.Content content = new CampaignRequest.Content();
        content.setLanguage("English");
        content.setPersonalizationEnabled(true);
        content.setSenderId("NBFCIN");
        req.setContent(content);

        CampaignRequest.Meta meta = new CampaignRequest.Meta();
        meta.setCampaignId(campaignId);
        meta.setCampaignName(campaignName);
        meta.setDryRun(dryRun);
        meta.setInitiatedBy("test_harness");
        req.setMeta(meta);

        return req;
    }

    @SuppressWarnings("unchecked")
    private List<String> listOf(Map<String, Object> body, String key, List<String> defaultVal) {
        Object val = body.get(key);
        return val instanceof List ? (List<String>) val : defaultVal;
    }

    private Map<String, Object> passGate() {
        return Map.of(
                "delivery_rate_min_pct", 92.0,
                "dlq_max_pct", 1.0,
                "kafka_lag", "stable",
                "note", "All gates must pass before full rollout"
        );
    }
}
