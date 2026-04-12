package com.nbfc.comm.router.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nbfc.comm.router.repository.ChannelConfigRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Collections;
import java.util.Map;
import java.util.Set;

/**
 * Redis-backed cache for channel configurations stored in the shared
 * {@code channel_configs} PostgreSQL table.
 *
 * <h3>How it works</h3>
 * <ol>
 *   <li>On first access for a channel, the config is loaded from PostgreSQL.
 *       JPA auto-decrypts {@code config_json} via {@link com.nbfc.comm.router.domain.AesEncryptionConverter}.</li>
 *   <li>The decrypted JSON is cached in Redis under the key
 *       {@code router:channel_config:{channel}} with a configurable TTL
 *       (default 60 s).</li>
 *   <li>All subsequent reads within the TTL window are served from Redis,
 *       avoiding DB round-trips on every Kafka message.</li>
 *   <li>When an admin saves updated credentials via the orchestrator's admin
 *       API, they call the router's {@code POST /v1/admin/config-cache/flush/{channel}}
 *       endpoint which calls {@link #evict(String)} to force an immediate
 *       reload on the next dispatch.</li>
 * </ol>
 *
 * <h3>Config key conventions per channel</h3>
 * <pre>
 *   sms       → service_plan_id, api_token, base_url, callback_url
 *   whatsapp  → project_id, app_id, key_id, key_secret, base_url
 *   email     → host, port, username, password, auth, starttls,
 *               sender_address, sender_name
 *   ivr       → provider, sid, api_key, api_token, caller_id,
 *               flow_url, callback_url
 * </pre>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ChannelConfigCacheService {

    private static final String CACHE_PREFIX = "router:channel_config:";

    private final ChannelConfigRepository channelConfigRepository;
    private final RedisTemplate<String, String> redisTemplate;
    private final ObjectMapper objectMapper;

    @Value("${channel.config.cache-ttl-seconds:60}")
    private long cacheTtlSeconds;

    // ── Public API ────────────────────────────────────────────────────────────

    /**
     * Returns the fully decrypted config map for {@code channel}.
     * Checks Redis first; falls back to PostgreSQL on a cache miss.
     *
     * @return config key-value map, or an empty map if no active config exists
     */
    public Map<String, Object> getConfig(String channel) {
        String cacheKey = CACHE_PREFIX + channel;

        // 1. Redis hit
        String cached = redisTemplate.opsForValue().get(cacheKey);
        if (cached != null) {
            return parseJson(channel, cached);
        }

        // 2. DB load + cache
        return channelConfigRepository.findByChannelAndIsActiveTrue(channel)
                .map(config -> {
                    String json = config.getConfigJson(); // already decrypted by JPA converter
                    redisTemplate.opsForValue()
                            .set(cacheKey, json, Duration.ofSeconds(cacheTtlSeconds));
                    log.debug("[CONFIG] Loaded config from DB for channel={}", channel);
                    return parseJson(channel, json);
                })
                .orElseGet(() -> {
                    log.warn("[CONFIG] No active config in DB for channel={} — adapters will use YAML fallbacks",
                            channel);
                    return Collections.emptyMap();
                });
    }

    /**
     * Convenience accessor: returns a single string config value, or
     * {@code fallback} if the key is absent.
     */
    public String getString(String channel, String key, String fallback) {
        Object val = getConfig(channel).get(key);
        return val != null ? val.toString() : fallback;
    }

    /**
     * Evicts the Redis cache for a specific channel.
     * The next call to {@link #getConfig(String)} will reload from PostgreSQL.
     */
    public void evict(String channel) {
        Boolean deleted = redisTemplate.delete(CACHE_PREFIX + channel);
        log.info("[CONFIG] Cache evicted for channel={} (key existed={})", channel, deleted);
    }

    /**
     * Evicts all cached channel configs (glob scan on the key prefix).
     * Use this after a bulk config update.
     */
    public void evictAll() {
        Set<String> keys = redisTemplate.keys(CACHE_PREFIX + "*");
        if (keys != null && !keys.isEmpty()) {
            Long count = redisTemplate.delete(keys);
            log.info("[CONFIG] Evicted {} channel config cache entries", count);
        }
    }

    // ── Internals ─────────────────────────────────────────────────────────────

    private Map<String, Object> parseJson(String channel, String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception e) {
            log.error("[CONFIG] Failed to parse config JSON for channel={}: {}", channel, e.getMessage());
            return Collections.emptyMap();
        }
    }
}
