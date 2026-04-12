package com.nbfc.comm.router.adapter.sinch;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.nbfc.comm.router.service.ChannelConfigCacheService;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Thread-safe service that obtains and caches a Sinch OAuth2 access token for
 * the Conversation (WhatsApp) API.
 *
 * <h3>Configuration precedence</h3>
 * <ol>
 *   <li>DB {@code channel_configs} row for channel {@code "whatsapp"}
 *       (keys: {@code key_id}, {@code key_secret}, {@code project_id})</li>
 *   <li>YAML {@code sinch.wa.*} properties (static fallback for local dev)</li>
 * </ol>
 *
 * <p>The cached token is invalidated automatically when the in-memory
 * {@link CachedToken} is within 60 s of expiry.  If an admin changes the
 * WhatsApp credentials and flushes the config cache, the token cache is also
 * cleared (next call to {@link #getAccessToken()} will refetch).
 */
@Slf4j
@Service
public class SinchTokenService {

    private static final String TOKEN_URL             = "https://auth.sinch.com/oauth2/token";
    private static final long   REFRESH_BUFFER_SECONDS = 60L;

    // YAML fallbacks
    @Value("${sinch.wa.key-id:}")
    private String fallbackKeyId;

    @Value("${sinch.wa.key-secret:}")
    private String fallbackKeySecret;

    @Value("${sinch.wa.project-id:}")
    private String fallbackProjectId;

    private final RestTemplate              restTemplate;
    private final ChannelConfigCacheService configCache;

    /**
     * Holds the current cached token alongside the credentials it was fetched
     * with, so that a credential change forces a re-fetch even before expiry.
     */
    private final AtomicReference<CachedToken> tokenRef = new AtomicReference<>();

    public SinchTokenService(RestTemplate restTemplate, ChannelConfigCacheService configCache) {
        this.restTemplate = restTemplate;
        this.configCache  = configCache;
    }

    // ── Public API ────────────────────────────────────────────────────────────

    /**
     * Returns a valid Sinch OAuth2 bearer token.
     * Uses the cached token if still fresh and credentials unchanged; otherwise
     * refreshes synchronously.
     */
    public String getAccessToken() {
        String keyId     = configCache.getString("whatsapp", "key_id",     fallbackKeyId);
        String keySecret = configCache.getString("whatsapp", "key_secret",  fallbackKeySecret);

        CachedToken cached = tokenRef.get();
        if (cached != null
                && !cached.isExpiredOrExpiringSoon()
                && keyId.equals(cached.keyId)) {
            return cached.accessToken;
        }
        return refreshToken(keyId, keySecret);
    }

    // ── Internals ─────────────────────────────────────────────────────────────

    private synchronized String refreshToken(String keyId, String keySecret) {
        // Double-check after acquiring the lock
        CachedToken cached = tokenRef.get();
        if (cached != null
                && !cached.isExpiredOrExpiringSoon()
                && keyId.equals(cached.keyId)) {
            return cached.accessToken;
        }

        String projectId = configCache.getString("whatsapp", "project_id", fallbackProjectId);
        log.info("Refreshing Sinch OAuth2 token for project={}", projectId);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
        headers.set(HttpHeaders.AUTHORIZATION, basicAuthHeader(keyId, keySecret));

        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("grant_type", "client_credentials");

        HttpEntity<MultiValueMap<String, String>> request = new HttpEntity<>(body, headers);

        ResponseEntity<TokenResponse> response = restTemplate.exchange(
                TOKEN_URL, HttpMethod.POST, request, TokenResponse.class);

        if (!response.getStatusCode().is2xxSuccessful() || response.getBody() == null) {
            throw new SinchException("Failed to obtain Sinch OAuth2 token: HTTP " + response.getStatusCode());
        }

        TokenResponse tr       = response.getBody();
        Instant       expiresAt = Instant.now().plusSeconds(tr.getExpiresIn());
        CachedToken   newToken  = new CachedToken(tr.getAccessToken(), expiresAt, keyId);
        tokenRef.set(newToken);

        log.info("Sinch OAuth2 token refreshed; expires at {}", expiresAt);
        return newToken.accessToken;
    }

    private String basicAuthHeader(String user, String password) {
        String encoded = Base64.getEncoder()
                .encodeToString((user + ":" + password).getBytes(StandardCharsets.UTF_8));
        return "Basic " + encoded;
    }

    // ── Inner types ───────────────────────────────────────────────────────────

    private static class CachedToken {
        final String  accessToken;
        final Instant expiresAt;
        final String  keyId;        // credential fingerprint to detect config changes

        CachedToken(String accessToken, Instant expiresAt, String keyId) {
            this.accessToken = accessToken;
            this.expiresAt   = expiresAt;
            this.keyId       = keyId;
        }

        boolean isExpiredOrExpiringSoon() {
            return Instant.now().isAfter(expiresAt.minusSeconds(REFRESH_BUFFER_SECONDS));
        }
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class TokenResponse {
        @JsonProperty("access_token") private String accessToken;
        @JsonProperty("expires_in")   private long   expiresIn;
        @JsonProperty("token_type")   private String tokenType;
    }
}
