package com.nbfc.comm.orchestrator.controller;

import com.nbfc.comm.orchestrator.config.DataSourceAdapterProperties;
import com.nbfc.comm.orchestrator.service.SegmentQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Admin endpoint that exposes the currently active data-source adapter configuration.
 *
 * <p>Used by the Flutter admin screen to show operators which database the engine
 * is reading from, without exposing secrets.
 */
@Slf4j
@RestController
@RequestMapping("/v1/admin")
@RequiredArgsConstructor
@Tag(name = "Admin", description = "Administrative endpoints for data source and adapter management")
public class AdminController {

    private final DataSourceAdapterProperties adapterProperties;
    private final SegmentQueryService segmentQueryService;

    /**
     * Returns the active adapter configuration and a live connectivity check.
     *
     * <p>Credentials are masked — only the last 4 characters of the password
     * and a redacted URL are returned.
     */
    @GetMapping("/datasource-status")
    @Operation(summary = "Get current data source adapter status and configuration")
    public ResponseEntity<Map<String, Object>> getDataSourceStatus() {
        DataSourceAdapterProperties.Source src = adapterProperties.getSource();
        String adapterType = adapterProperties.getAdapter();

        boolean connected = false;
        String connectionError = null;
        int estimatedRecords = 0;

        // Perform a live connectivity check via a lightweight count query
        try {
            estimatedRecords = segmentQueryService.estimateSegmentSize(Map.of());
            connected = true;
        } catch (Exception e) {
            connectionError = e.getClass().getSimpleName() + ": " + e.getMessage();
            log.warn("[ADMIN] Data source connectivity check failed: {}", connectionError);
        }

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("adapter_type", adapterType);
        response.put("connected", connected);
        response.put("estimated_total_records", estimatedRecords);
        response.put("last_checked", Instant.now().toString());
        if (connectionError != null) {
            response.put("connection_error", connectionError);
        }

        // Config details (sanitised)
        Map<String, Object> config = new LinkedHashMap<>();
        config.put("page_size", adapterProperties.getPageSize());

        if ("mongodb".equals(adapterType)) {
            config.put("database", src.getMongoDatabase());
            config.put("collection", src.getMongoCollection());
            config.put("uri_masked", maskSecret(src.getMongoUri()));
        } else if (!"mock".equals(adapterType) && !"cassandra".equals(adapterType)) {
            config.put("table_name", src.getTableName());
            config.put("jdbc_url_masked", maskJdbcUrl(src.getJdbcUrl()));
            config.put("driver", src.getDriverClassName());
        }

        // Column mappings (full — not sensitive)
        config.put("column_mappings", src.getColumnMappings());
        response.put("config", config);

        return ResponseEntity.ok(response);
    }

    // ── Helpers ────────────────────────────────────────────────────────────

    /** Shows host/db but hides auth credentials from URLs like jdbc:postgresql://user:pass@host/db */
    private String maskJdbcUrl(String url) {
        if (url == null) return null;
        return url.replaceAll("://[^@]*@", "://*****@");
    }

    private String maskSecret(String secret) {
        if (secret == null) return null;
        if (secret.length() <= 8) return "****";
        return secret.substring(0, 6) + "..." + secret.substring(secret.length() - 4);
    }
}
