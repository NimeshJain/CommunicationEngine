package com.nbfc.comm.orchestrator.controller;

import com.nbfc.comm.orchestrator.domain.SegmentSourceConfig;
import com.nbfc.comm.orchestrator.repository.SegmentSourceConfigRepository;
import com.nbfc.comm.orchestrator.service.SegmentConfigService;
import com.nbfc.comm.orchestrator.service.SegmentQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Admin controller for dynamic data source management.
 * Allows operators to switch, test, and update data source configurations
 * without redeployment.
 */
@Slf4j
@RestController
@RequestMapping("/v1/admin")
@RequiredArgsConstructor
@Tag(name = "Admin", description = "Administrative endpoints for data source and adapter management")
public class AdminController {

    private final SegmentConfigService configService;
    private final SegmentSourceConfigRepository repository;
    private final SegmentQueryService segmentQueryService;

    @GetMapping("/datasource-status")
    @Operation(summary = "Get current active data source configuration and status")
    public ResponseEntity<Map<String, Object>> getDataSourceStatus() {
        SegmentSourceConfig config = configService.getActiveConfig();

        boolean connected = false;
        String connectionError = null;
        int estimatedRecords = 0;

        try {
            estimatedRecords = segmentQueryService.estimateSegmentSize(Map.of());
            connected = true;
        } catch (Exception e) {
            connectionError = e.getClass().getSimpleName() + ": " + e.getMessage();
        }

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("adapter_type", config.getAdapterType());
        response.put("connected", connected);
        response.put("estimated_total_records", estimatedRecords);
        response.put("last_checked", Instant.now().toString());
        if (connectionError != null)
            response.put("connection_error", connectionError);

        Map<String, Object> maskedDetails = new LinkedHashMap<>();
        config.getConnectionDetails().forEach((k, v) -> {
            if (isSecretKey(k))
                maskedDetails.put(k, maskSecret(v));
            else
                maskedDetails.put(k, v);
        });

        response.put("config", Map.of(
                "name", config.getName(),
                "source_expression", config.getSourceExpression(),
                "connection_details", maskedDetails,
                "column_mappings", config.getColumnMappings()));

        return ResponseEntity.ok(response);
    }

    @PutMapping("/datasource-config")
    @Operation(summary = "Update the active data source configuration")
    public ResponseEntity<SegmentSourceConfig> updateConfig(@RequestBody SegmentSourceConfig newConfig) {
        log.info("[ADMIN] Updating data source configuration: {}", newConfig.getName());

        // Mark all others as inactive
        repository.findAll().forEach(c -> {
            c.setActive(false);
            repository.save(c);
        });

        newConfig.setActive(true);
        SegmentSourceConfig saved = repository.save(newConfig);
        configService.clearCache(); // Force immediate reconnection

        return ResponseEntity.ok(saved);
    }

    @PostMapping("/datasource-test")
    @Operation(summary = "Test connectivity and schema mapping of a new configuration")
    public ResponseEntity<Map<String, Object>> testConfig(@RequestBody SegmentSourceConfig testConfig) {
        Map<String, Object> response = new LinkedHashMap<>();
        try {
            int count = segmentQueryService.estimateSegmentSize(Map.of(), testConfig);
            response.put("status", "SUCCESS");
            response.put("message", "Connected successfully. Estimated record count: " + count);
            response.put("reachable", true);
            response.put("record_count", count);
        } catch (Exception e) {
            response.put("status", "FAILURE");
            response.put("message", e.getClass().getSimpleName() + ": " + e.getMessage());
            response.put("reachable", false);
        }
        return ResponseEntity.ok(response);
    }

    private boolean isSecretKey(String key) {
        String k = key.toLowerCase();
        return k.contains("pass") || k.contains("uri") || k.contains("url") || k.contains("secret");
    }

    private String maskSecret(String secret) {
        if (secret == null)
            return null;
        if (secret.length() <= 8)
            return "****";
        return secret.substring(0, 6) + "..." + secret.substring(secret.length() - 4);
    }
}
