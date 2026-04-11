package com.nbfc.comm.orchestrator.controller;

import com.nbfc.comm.orchestrator.domain.CampaignRequest;
import com.nbfc.comm.orchestrator.service.SegmentQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/**
 * Provides a segment estimation endpoint that lets operators preview the eligible
 * customer pool size for a given set of filters <strong>before</strong> launching
 * a campaign — a mandatory pre-check step for large-scale communications.
 */
@RestController
@RequestMapping("/v1/segments")
@RequiredArgsConstructor
@Tag(name = "Segment", description = "Customer segment estimation and pre-flight checks")
public class SegmentController {

    private final SegmentQueryService segmentQueryService;

    /**
     * Estimate the number of customers that match the given segment filters.
     *
     * <p>This is a <em>read-only</em> operation — no campaign is created.
     * Use this endpoint before launching a campaign to verify the eligible pool.
     *
     * @param productType  loan product type, e.g. HOME_LOAN
     * @param loanStatus   loan status, e.g. ACTIVE, NPA
     * @param dpdBucket    DPD bucket: 0, 1-30, 31-60, 61-90, 90+
     * @param geography    geographic zone: NORTH, SOUTH, EAST, WEST
     * @param branch       branch code, e.g. BLR_001
     * @param riskGrade    risk grade: A, B, C, D
     * @param loanAmount   loan amount range, e.g. 100000-500000
     * @param customerType customer type: INDIVIDUAL, SME, CORPORATE
     */
    @GetMapping("/estimate")
    @Operation(summary = "Estimate eligible customer pool size (pre-flight check before campaign launch)")
    public ResponseEntity<Map<String, Object>> estimateSegment(
            @RequestParam(required = false) String productType,
            @RequestParam(required = false) String loanStatus,
            @RequestParam(required = false) String dpdBucket,
            @RequestParam(required = false) String geography,
            @RequestParam(required = false) String branch,
            @RequestParam(required = false) String riskGrade,
            @RequestParam(required = false) String loanAmount,
            @RequestParam(required = false) String customerType) {

        Map<String, String> filters = new HashMap<>();
        if (StringUtils.hasText(productType))  filters.put("product_type",  productType);
        if (StringUtils.hasText(loanStatus))   filters.put("loan_status",   loanStatus);
        if (StringUtils.hasText(dpdBucket))    filters.put("dpd_bucket",    dpdBucket);
        if (StringUtils.hasText(geography))    filters.put("geography",     geography);
        if (StringUtils.hasText(branch))       filters.put("branch",        branch);
        if (StringUtils.hasText(riskGrade))    filters.put("risk_grade",    riskGrade);
        if (StringUtils.hasText(loanAmount))   filters.put("loan_amount",   loanAmount);
        if (StringUtils.hasText(customerType)) filters.put("customer_type", customerType);

        int estimatedCount = segmentQueryService.estimateSegmentSize(filters);

        Map<String, Object> response = new HashMap<>();
        response.put("estimated_count", estimatedCount);
        response.put("active_adapter", segmentQueryService.getActiveAdapterName());
        response.put("filters_applied", filters);
        response.put("timestamp", Instant.now().toString());
        response.put("pre_check_passed", estimatedCount > 0);
        response.put("warning", estimatedCount == 0
                ? "No customers match the given filters. Campaign launch is blocked."
                : null);

        return ResponseEntity.ok(response);
    }
}
