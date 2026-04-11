package com.nbfc.comm.orchestrator.controller;

import com.nbfc.comm.orchestrator.domain.Campaign;
import com.nbfc.comm.orchestrator.domain.CampaignRequest;
import com.nbfc.comm.orchestrator.domain.CampaignResponse;
import com.nbfc.comm.orchestrator.repository.CampaignRepository;
import com.nbfc.comm.orchestrator.service.CampaignOrchestratorService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.NoSuchElementException;

@RestController
@RequestMapping("/v1/campaigns")
@RequiredArgsConstructor
@Tag(name = "Campaign Orchestrator", description = "Post-disbursement communication campaigns")
public class CampaignController {

    private final CampaignOrchestratorService orchestratorService;
    private final CampaignRepository          campaignRepository;

    // ── Launch ─────────────────────────────────────────────────────────────

    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "Launch a post-disbursement communication campaign")
    public ResponseEntity<CampaignResponse> launchCampaign(
            @Valid @RequestBody CampaignRequest request) {
        CampaignResponse response = orchestratorService.launchCampaign(request);
        return ResponseEntity.accepted().body(response);
    }

    // ── List ───────────────────────────────────────────────────────────────

    @GetMapping
    @Operation(summary = "List all campaigns ordered by newest first")
    public ResponseEntity<List<Campaign>> listCampaigns(
            @RequestParam(required = false) String status) {
        List<Campaign> campaigns = status != null
            ? campaignRepository.findByStatus(status)
            : campaignRepository.findAll();
        return ResponseEntity.ok(campaigns);
    }

    // ── Get ────────────────────────────────────────────────────────────────

    @GetMapping("/{campaignId}")
    @Operation(summary = "Get campaign details by ID")
    public ResponseEntity<Campaign> getCampaign(@PathVariable String campaignId) {
        return campaignRepository.findById(campaignId)
            .map(ResponseEntity::ok)
            .orElse(ResponseEntity.notFound().build());
    }

    // ── Status ─────────────────────────────────────────────────────────────

    @GetMapping("/{campaignId}/status")
    @Operation(summary = "Get current execution status of a campaign")
    public ResponseEntity<CampaignResponse> getCampaignStatus(@PathVariable String campaignId) {
        return campaignRepository.findById(campaignId)
            .map(c -> ResponseEntity.ok(CampaignResponse.builder()
                .campaignId(c.getId())
                .status(c.getStatus())
                .estimatedReach(c.getEstimatedReach())
                .message("totalSent=" + c.getTotalSent()
                    + ", totalDelivered=" + c.getTotalDelivered()
                    + ", totalFailed=" + c.getTotalFailed())
                .build()))
            .orElse(ResponseEntity.notFound().build());
    }

    // ── Pause ──────────────────────────────────────────────────────────────

    @PostMapping("/{campaignId}/pause")
    @Operation(summary = "Pause an active campaign")
    public ResponseEntity<Void> pauseCampaign(@PathVariable String campaignId) {
        try {
            orchestratorService.pauseCampaign(campaignId);
            return ResponseEntity.ok().build();
        } catch (NoSuchElementException e) {
            return ResponseEntity.notFound().build();
        }
    }

    // ── Resume ─────────────────────────────────────────────────────────────

    @PostMapping("/{campaignId}/resume")
    @Operation(summary = "Resume a paused campaign")
    public ResponseEntity<Void> resumeCampaign(@PathVariable String campaignId) {
        try {
            orchestratorService.resumeCampaign(campaignId);
            return ResponseEntity.ok().build();
        } catch (NoSuchElementException e) {
            return ResponseEntity.notFound().build();
        }
    }
}
