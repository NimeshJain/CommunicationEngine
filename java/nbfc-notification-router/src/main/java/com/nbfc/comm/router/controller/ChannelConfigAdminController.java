package com.nbfc.comm.router.controller;

import com.nbfc.comm.router.service.ChannelConfigCacheService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Admin REST API for managing the router's channel-config cache.
 *
 * <h3>Workflow</h3>
 * <ol>
 *   <li>Admin saves new credentials via the orchestrator's
 *       {@code PUT :8081/v1/admin/config/{channel}} endpoint — this writes the
 *       AES-encrypted JSON to the shared {@code channel_configs} table.</li>
 *   <li>Admin calls {@code POST :8084/v1/admin/config-cache/flush/{channel}}
 *       on this router to evict the Redis cache immediately, so the next
 *       dispatched notification picks up the new credentials without waiting
 *       for the 60-second TTL to expire.</li>
 * </ol>
 *
 * <p>The read endpoint ({@code GET /{channel}}) lets an admin verify what
 * config the router is currently using — useful for debugging credential
 * mismatch issues.
 *
 * <p>Base path: {@code /v1/admin/config-cache}
 */
@RestController
@RequestMapping("/v1/admin/config-cache")
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
@Tag(name = "Channel Config Cache", description = "Manage the router's live channel configuration cache")
public class ChannelConfigAdminController {

    private final ChannelConfigCacheService configCache;

    // ── Read ──────────────────────────────────────────────────────────────────

    /**
     * Returns the currently active (cached or freshly loaded) config for a channel.
     *
     * <p>Sensitive fields such as {@code password}, {@code api_token}, and
     * {@code key_secret} are masked in the response.
     */
    @GetMapping("/{channel}")
    @Operation(summary = "Get active channel config",
               description = "Returns the decrypted config the router is currently using. Sensitive fields are masked.")
    public ResponseEntity<Map<String, Object>> getConfig(@PathVariable String channel) {
        Map<String, Object> config = configCache.getConfig(channel);
        if (config.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(maskSensitiveFields(config));
    }

    // ── Cache flush ───────────────────────────────────────────────────────────

    /**
     * Evicts the Redis cache for a specific channel, forcing the router to reload
     * credentials from PostgreSQL on the next dispatch.
     *
     * <p>Call this immediately after saving new credentials via the orchestrator
     * admin API to apply changes without waiting for the TTL to expire.
     */
    @PostMapping("/flush/{channel}")
    @Operation(summary = "Flush config cache for a channel",
               description = "Evicts the Redis cache entry so the next dispatch reloads from DB.")
    public ResponseEntity<Map<String, String>> flushChannel(@PathVariable String channel) {
        configCache.evict(channel);
        return ResponseEntity.ok(Map.of(
                "status",  "FLUSHED",
                "channel", channel,
                "message", "Cache evicted for channel '" + channel + "'. "
                           + "Next dispatch will reload from DB."
        ));
    }

    /**
     * Evicts the Redis cache for ALL channels in one call.
     * Use after a bulk credential rotation.
     */
    @PostMapping("/flush")
    @Operation(summary = "Flush config cache for all channels",
               description = "Evicts all channel config cache entries in Redis.")
    public ResponseEntity<Map<String, String>> flushAll() {
        configCache.evictAll();
        return ResponseEntity.ok(Map.of(
                "status",  "FLUSHED_ALL",
                "message", "All channel config cache entries evicted."
        ));
    }

    // ── Internals ─────────────────────────────────────────────────────────────

    private Map<String, Object> maskSensitiveFields(Map<String, Object> config) {
        // Return a copy with sensitive values replaced
        java.util.Map<String, Object> masked = new java.util.LinkedHashMap<>(config);
        for (String key : new String[]{"password", "api_token", "key_secret", "api_key"}) {
            if (masked.containsKey(key)) {
                masked.put(key, "***");
            }
        }
        return masked;
    }
}
