package com.nbfc.comm.router.adapter.sinch;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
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
 * Thread-safe service that obtains and caches a Sinch OAuth2 access token.
 *
 * <p>The token is refreshed proactively when it is within 60 seconds of expiry
 * so that in-flight requests are never blocked waiting for a new token.
 *
 * <p>Thread-safety is achieved via an {@link AtomicReference} holding an immutable
 * {@link CachedToken} snapshot; no explicit synchronization is needed for reads.
 * Token refresh is synchronized to prevent concurrent refresh stampedes.
 */
@Slf4j
@Service
public class SinchTokenService {

    private static final String TOKEN_URL = "https://auth.sinch.com/oauth2/token";
    /** Refresh the token this many seconds before it actually expires. */
    private static final long REFRESH_BUFFER_SECONDS = 60L;

    @Value("${sinch.wa.key-id}")
    private String keyId;

    @Value("${sinch.wa.key-secret}")
    private String keySecret;

    @Value("${sinch.wa.project-id}")
    private String projectId;

    private final RestTemplate restTemplate;
    private final AtomicReference<CachedToken> tokenRef = new AtomicReference<>();

    public SinchTokenService(RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    // -----------------------------------------------------------------------
    // Public API
    // -----------------------------------------------------------------------

    /**
     * Returns a valid Sinch OAuth2 bearer token.
     *
     * <p>Returns the cached token if it is still fresh; otherwise refreshes
     * synchronously before returning.
     *
     * @return raw access token string (without the "Bearer " prefix)
     */
    public String getAccessToken() {
        CachedToken cached = tokenRef.get();
        if (cached != null && !cached.isExpiredOrExpiringSoon()) {
            return cached.accessToken;
        }
        return refreshToken();
    }

    // -----------------------------------------------------------------------
    // Internals
    // -----------------------------------------------------------------------

    /**
     * Fetches a fresh token from the Sinch auth endpoint.
     *
     * <p>Synchronized to prevent multiple concurrent refresh calls when the
     * cached token has just expired.  The double-checked pattern ensures that
     * only the first thread actually calls the remote endpoint.
     *
     * @return the newly fetched access token
     */
    private synchronized String refreshToken() {
        // Double-check: another thread may have refreshed while we were waiting
        CachedToken cached = tokenRef.get();
        if (cached != null && !cached.isExpiredOrExpiringSoon()) {
            return cached.accessToken;
        }

        log.info("Refreshing Sinch OAuth2 token for project={}", projectId);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
        headers.set(HttpHeaders.AUTHORIZATION, basicAuthHeader(keyId, keySecret));

        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("grant_type", "client_credentials");

        HttpEntity<MultiValueMap<String, String>> request = new HttpEntity<>(body, headers);

        ResponseEntity<TokenResponse> response = restTemplate.exchange(
                TOKEN_URL,
                HttpMethod.POST,
                request,
                TokenResponse.class
        );

        if (!response.getStatusCode().is2xxSuccessful() || response.getBody() == null) {
            throw new SinchException("Failed to obtain Sinch OAuth2 token: HTTP " + response.getStatusCode());
        }

        TokenResponse tokenResponse = response.getBody();
        Instant expiresAt = Instant.now().plusSeconds(tokenResponse.getExpiresIn());
        CachedToken newToken = new CachedToken(tokenResponse.getAccessToken(), expiresAt);
        tokenRef.set(newToken);

        log.info("Sinch OAuth2 token refreshed; expires at {}", expiresAt);
        return newToken.accessToken;
    }

    private String basicAuthHeader(String user, String password) {
        String credentials = user + ":" + password;
        String encoded = Base64.getEncoder()
                .encodeToString(credentials.getBytes(StandardCharsets.UTF_8));
        return "Basic " + encoded;
    }

    // -----------------------------------------------------------------------
    // Inner types
    // -----------------------------------------------------------------------

    /** Immutable snapshot of a cached access token and its expiry instant. */
    private static class CachedToken {
        final String accessToken;
        final Instant expiresAt;

        CachedToken(String accessToken, Instant expiresAt) {
            this.accessToken = accessToken;
            this.expiresAt = expiresAt;
        }

        boolean isExpiredOrExpiringSoon() {
            return Instant.now().isAfter(expiresAt.minusSeconds(REFRESH_BUFFER_SECONDS));
        }
    }

    /** Minimal JSON response POJO for the Sinch token endpoint. */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class TokenResponse {

        @JsonProperty("access_token")
        private String accessToken;

        @JsonProperty("expires_in")
        private long expiresIn;

        @JsonProperty("token_type")
        private String tokenType;
    }
}
