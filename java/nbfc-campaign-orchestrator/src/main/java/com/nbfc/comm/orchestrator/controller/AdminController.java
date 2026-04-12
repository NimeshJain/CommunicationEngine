import com.nbfc.comm.orchestrator.domain.SegmentSourceConfig;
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

    private final SegmentConfigService configService;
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
        SegmentSourceConfig config = configService.getActiveConfig();
        String adapterType = config.getAdapterType();

        boolean connected = false;
        String connectionError = null;
        int estimatedRecords = 0;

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
        if (connectionError != null) response.put("connection_error", connectionError);

        Map<String, Object> details = new LinkedHashMap<>();
        if ("mongodb".equalsIgnoreCase(adapterType)) {
            details.put("database", config.getMongoDatabase());
            details.put("collection", config.getMongoCollection());
            details.put("uri_masked", maskSecret(config.getMongoUri()));
        } else if (!"mock".equalsIgnoreCase(adapterType) && !"cassandra".equalsIgnoreCase(adapterType)) {
            details.put("source_expression", config.getSourceExpression());
            details.put("jdbc_url_masked", maskJdbcUrl(config.getJdbcUrl()));
            details.put("driver", config.getDriverClassName());
            details.put("username", config.getUsername());
        }

        details.put("column_mappings", config.getColumnMappings());
        response.put("config", details);

        return ResponseEntity.ok(response);
    }

    @PutMapping("/datasource-config")
    @Operation(summary = "Update the active data source configuration at runtime")
    public ResponseEntity<SegmentSourceConfig> updateConfig(@RequestBody SegmentSourceConfig config) {
        log.info("[ADMIN] Updating dynamic data source config. Type={}", config.getAdapterType());
        return ResponseEntity.ok(configService.saveConfig(config));
    }

    @PostMapping("/datasource-test")
    @Operation(summary = "Test a data source configuration without saving it")
    public ResponseEntity<Map<String, Object>> testConfig(@RequestBody SegmentSourceConfig config) {
        log.info("[ADMIN] Testing data source config. Type={}", config.getAdapterType());
        Map<String, Object> result = new LinkedHashMap<>();
        try {
            // Perform a live count check using the provided (unsaved) config
            int count = segmentQueryService.estimateSegmentSize(Map.of(), config);
            
            result.put("success", true);
            result.put("matching_records", count);
            result.put("message", "Connectivity successful. Found " + count + " records.");
        } catch (Exception e) {
            log.error("[ADMIN] Connection test failed for type={}", config.getAdapterType(), e);
            result.put("success", false);
            result.put("error", e.getClass().getSimpleName() + ": " + e.getMessage());
        }
        return ResponseEntity.ok(result);
    }

    // ── Helpers ────────────────────────────────────────────────────────────

    /** Shows host/db but hides auth credentials from URLs */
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
