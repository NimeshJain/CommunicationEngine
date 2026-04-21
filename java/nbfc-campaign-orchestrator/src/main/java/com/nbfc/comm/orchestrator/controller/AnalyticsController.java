package com.nbfc.comm.orchestrator.controller;

import com.nbfc.comm.orchestrator.domain.dto.AnalyticsDTOs.CampaignAnalytics;
import com.nbfc.comm.orchestrator.domain.dto.AnalyticsDTOs.ChannelAnalyticsSummary;
import com.nbfc.comm.orchestrator.domain.dto.AnalyticsDTOs.TrendPoint;
import com.nbfc.comm.orchestrator.service.AnalyticsService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/v1/analytics")
@RequiredArgsConstructor
@CrossOrigin(origins = "*") // For local Flutter development
public class AnalyticsController {

    private final AnalyticsService analyticsService;

    @GetMapping("/summary")
    public ResponseEntity<List<ChannelAnalyticsSummary>> getOverallSummary() {
        return ResponseEntity.ok(analyticsService.getOverallSummary());
    }

    @GetMapping("/campaigns/{campaignId}")
    public ResponseEntity<CampaignAnalytics> getCampaignAnalytics(@PathVariable String campaignId) {
        return ResponseEntity.ok(analyticsService.getCampaignAnalytics(campaignId));
    }

    @GetMapping("/trends")
    public ResponseEntity<List<TrendPoint>> getDeliveryTrends(
            @RequestParam(defaultValue = "7") int days) {
        return ResponseEntity.ok(analyticsService.getDeliveryTrends(days));
    }
}
