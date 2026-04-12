package com.nbfc.comm.router.adapter.ivr;

import com.nbfc.comm.router.domain.NotificationEvent;
import com.nbfc.comm.router.service.ChannelConfigCacheService;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

/**
 * Adapter that initiates outbound IVR (Interactive Voice Response) calls via
 * the Exotel REST API — the most widely used IVR provider for Indian NBFCs.
 *
 * <h3>How it works</h3>
 * <ol>
 *   <li>Exotel receives a {@code POST /Calls/connect} request with the customer
 *       mobile, the caller ID (DID), and the ExoML flow URL that defines the
 *       prerecorded message or TTS script to play.</li>
 *   <li>Exotel dials the customer and plays the flow when they answer.</li>
 *   <li>Exotel posts a call-status callback to the configured
 *       {@code callback_url} (handled by {@link IvrWebhookController}).</li>
 * </ol>
 *
 * <h3>Config keys in {@code channel_configs} for channel {@code "ivr"}</h3>
 * <pre>
 *   provider      — must be "exotel"
 *   sid           — Exotel Account SID
 *   api_key       — Exotel API key (used as HTTP Basic username)
 *   api_token     — Exotel API token (used as HTTP Basic password)
 *   caller_id     — Virtual number / DID in E.164 format
 *   flow_url      — ExoML flow URL (per-touchpoint overrides supported)
 *   callback_url  — Status callback URL posted by Exotel after call ends
 *   time_limit    — Max call duration in seconds (default: 120)
 * </pre>
 *
 * <p>Per-touchpoint flow URLs can be stored as
 * {@code flow_url_EMI_REMINDER_3D}, etc. The adapter falls back to
 * {@code flow_url} when no touchpoint-specific URL exists.
 *
 * <p>Each call is protected by the {@code exotel-ivr} Resilience4j circuit breaker.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class IvrAdapter {

    private static final String EXOTEL_API_BASE = "https://api.exotel.com/v1/Accounts";

    private final RestTemplate              restTemplate;
    private final ChannelConfigCacheService configCache;

    // ── Public API ────────────────────────────────────────────────────────────

    /**
     * Initiates an outbound IVR call to the customer's mobile number.
     *
     * @param event the notification event containing the customer mobile and
     *              touchpoint (used to select the correct IVR flow)
     * @return Exotel {@code CallSid} for DLR correlation
     * @throws IvrException if the API returns an error or config is missing
     */
    @CircuitBreaker(name = "exotel-ivr", fallbackMethod = "makeCallFallback")
    public String makeCall(NotificationEvent event) {
        Map<String, Object> cfg = configCache.getConfig("ivr");

        String sid         = getRequired(cfg, "sid",         "IVR SID");
        String apiKey      = getRequired(cfg, "api_key",     "IVR API key");
        String apiToken    = getRequired(cfg, "api_token",   "IVR API token");
        String callerId    = getRequired(cfg, "caller_id",   "IVR caller ID");
        String callbackUrl = getString(cfg, "callback_url",  "");
        String timeLimit   = getString(cfg, "time_limit",    "120");

        // Touchpoint-specific flow URL takes precedence over the default
        String flowUrl = getString(cfg, "flow_url_" + event.getTouchpoint(),
                                   getRequired(cfg, "flow_url", "IVR flow URL"));

        String mobile = event.getMobile();
        String url    = EXOTEL_API_BASE + "/" + sid + "/Calls/connect.json";

        log.debug("Initiating IVR call via Exotel: url={}, to={}, touchpoint={}, flow={}",
                url, mobile, event.getTouchpoint(), flowUrl);

        MultiValueMap<String, String> formData = new LinkedMultiValueMap<>();
        formData.add("From",           callerId);
        formData.add("To",             mobile);
        formData.add("CallerId",       callerId);
        formData.add("Url",            flowUrl);
        formData.add("TimeLimit",      timeLimit);
        formData.add("Record",         "false");
        if (!callbackUrl.isBlank()) {
            formData.add("StatusCallback", callbackUrl);
        }

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
        headers.set(HttpHeaders.AUTHORIZATION, basicAuthHeader(apiKey, apiToken));

        HttpEntity<MultiValueMap<String, String>> requestEntity = new HttpEntity<>(formData, headers);

        try {
            ResponseEntity<String> response = restTemplate.exchange(
                    url, HttpMethod.POST, requestEntity, String.class);

            if (!response.getStatusCode().is2xxSuccessful() || response.getBody() == null) {
                throw new IvrException("Exotel IVR API returned HTTP " + response.getStatusCode()
                        + " for mobile=" + mobile);
            }

            // Exotel returns JSON: extract CallSid
            String callSid = extractCallSid(response.getBody());
            log.info("IVR call initiated via Exotel: callSid={}, mobile={}, touchpoint={}",
                    callSid, mobile, event.getTouchpoint());
            return callSid;

        } catch (HttpClientErrorException | HttpServerErrorException ex) {
            log.error("Exotel IVR API HTTP error: status={}, body={}",
                    ex.getStatusCode(), ex.getResponseBodyAsString());
            throw new IvrException("Exotel IVR API error: " + ex.getStatusCode()
                    + " — " + ex.getResponseBodyAsString(), ex);
        } catch (IvrException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("Unexpected error calling Exotel IVR API for mobile={}", mobile, ex);
            throw new IvrException("Unexpected error initiating IVR call: " + ex.getMessage(), ex);
        }
    }

    /** Resilience4j fallback — circuit open or repeated failures. */

    public String makeCallFallback(NotificationEvent event, Throwable t) {
        log.error("Exotel IVR circuit-breaker fallback triggered for mobile={}: {}",
                event.getMobile(), t.getMessage());
        throw new IvrException("IVR circuit open — unable to call " + event.getMobile(), t);
    }

    // ── Internals ─────────────────────────────────────────────────────────────

    /**
     * Extracts the {@code CallSid} from Exotel's JSON response.
     * Response shape: {@code {"Call":{"Sid":"...","Status":"in-progress",...}}}
     */
    private String extractCallSid(String responseBody) {
        // Simple string extraction to avoid pulling in full JSON parsing here;
        // a robust implementation would use ObjectMapper
        int sidStart = responseBody.indexOf("\"Sid\"");
        if (sidStart < 0) {
            log.warn("[IVR] Exotel response missing Sid field — response preview: {}",
                    responseBody.substring(0, Math.min(responseBody.length(), 200)));
            return "UNKNOWN_SID";
        }
        int colonIdx = responseBody.indexOf(":", sidStart);
        int quoteOpen  = responseBody.indexOf("\"", colonIdx);
        int quoteClose = responseBody.indexOf("\"", quoteOpen + 1);
        return (quoteOpen >= 0 && quoteClose > quoteOpen)
                ? responseBody.substring(quoteOpen + 1, quoteClose)
                : "UNKNOWN_SID";
    }

    private String basicAuthHeader(String user, String password) {
        String encoded = Base64.getEncoder()
                .encodeToString((user + ":" + password).getBytes(StandardCharsets.UTF_8));
        return "Basic " + encoded;
    }

    private String getRequired(Map<String, Object> cfg, String key, String label) {
        Object val = cfg.get(key);
        if (val == null || val.toString().isBlank()) {
            throw new IvrException("IVR channel config missing required field '" + key +
                    "' (" + label + "). Configure via PUT /v1/admin/config/ivr on the orchestrator.");
        }
        return val.toString();
    }

    private String getString(Map<String, Object> cfg, String key, String fallback) {
        Object val = cfg.get(key);
        return val != null ? val.toString() : fallback;
    }
}
