package com.nbfc.comm.router.adapter.sinch;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.nbfc.comm.router.service.ChannelConfigCacheService;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestTemplate;

import java.util.List;

/**
 * Adapter that dispatches SMS messages via the Sinch SMS REST API (XMS v1).
 *
 * <h3>Configuration precedence</h3>
 * <ol>
 *   <li>DB {@code channel_configs} row for channel {@code "sms"} (live, admin-managed)</li>
 *   <li>YAML {@code sinch.sms.*} properties (static fallback for local dev)</li>
 * </ol>
 *
 * <p>Config keys expected in the DB JSON blob:
 * <pre>
 *   service_plan_id  — Sinch service plan ID
 *   api_token        — Bearer token
 *   base_url         — https://us.sms.api.sinch.com/xms/v1
 *   callback_url     — DLR callback URL for this service
 * </pre>
 *
 * <p>Each call is protected by the {@code sinch-sms} Resilience4j circuit breaker.
 */
@Slf4j
@Service
public class SinchSmsAdapter {

    // YAML fallbacks — used when DB config is absent (local dev / first boot)
    @Value("${sinch.sms.service-plan-id:}")
    private String fallbackServicePlanId;

    @Value("${sinch.sms.api-token:}")
    private String fallbackApiToken;

    @Value("${sinch.sms.base-url:https://us.sms.api.sinch.com/xms/v1}")
    private String fallbackBaseUrl;

    @Value("${sinch.sms.callback-url:}")
    private String fallbackCallbackUrl;

    private final RestTemplate            restTemplate;
    private final ChannelConfigCacheService configCache;

    public SinchSmsAdapter(RestTemplate restTemplate, ChannelConfigCacheService configCache) {
        this.restTemplate  = restTemplate;
        this.configCache   = configCache;
    }

    // ── Public API ────────────────────────────────────────────────────────────

    /**
     * Sends a single SMS via the Sinch XMS batch endpoint.
     *
     * @param mobile          recipient mobile in E.164 format
     * @param messageBody     the fully resolved SMS text
     * @param clientReference opaque reference echoed in the DLR callback
     * @param senderId        alphanumeric sender ID or short-code
     * @return Sinch batch ID for DLR correlation
     * @throws SinchException if the API returns a non-2xx response
     */
    @CircuitBreaker(name = "sinch-sms", fallbackMethod = "sendSmsFallback")
    public String sendSms(String mobile, String messageBody, String clientReference, String senderId) {
        // Resolve config: DB first, YAML fallback
        String servicePlanId = configCache.getString("sms", "service_plan_id", fallbackServicePlanId);
        String apiToken      = configCache.getString("sms", "api_token",        fallbackApiToken);
        String baseUrl       = configCache.getString("sms", "base_url",         fallbackBaseUrl);
        String callbackUrl   = configCache.getString("sms", "callback_url",     fallbackCallbackUrl);

        String url = baseUrl + "/" + servicePlanId + "/batches";
        log.debug("Sending SMS via Sinch: url={}, recipient={}, clientRef={}", url, mobile, clientReference);

        SinchSmsRequest requestBody = new SinchSmsRequest();
        requestBody.setTo(List.of(mobile));
        requestBody.setBody(messageBody);
        requestBody.setDeliveryReport("per_recipient");
        requestBody.setClientReference(clientReference);
        requestBody.setFrom(senderId);
        requestBody.setCallbackUrl(callbackUrl);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(apiToken);

        HttpEntity<SinchSmsRequest> requestEntity = new HttpEntity<>(requestBody, headers);

        try {
            ResponseEntity<SinchSmsResponse> response = restTemplate.exchange(
                    url, HttpMethod.POST, requestEntity, SinchSmsResponse.class);

            if (!response.getStatusCode().is2xxSuccessful() || response.getBody() == null) {
                throw new SinchException("Sinch SMS API returned HTTP " + response.getStatusCode()
                        + " for recipient=" + mobile);
            }

            String batchId = response.getBody().getId();
            log.info("SMS dispatched via Sinch: batchId={}, recipient={}", batchId, mobile);
            return batchId;

        } catch (HttpClientErrorException | HttpServerErrorException ex) {
            log.error("Sinch SMS API HTTP error: status={}, body={}", ex.getStatusCode(),
                    ex.getResponseBodyAsString());
            throw new SinchException("Sinch SMS API error: " + ex.getStatusCode()
                    + " — " + ex.getResponseBodyAsString(), ex);
        } catch (SinchException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("Unexpected error calling Sinch SMS API for recipient={}", mobile, ex);
            throw new SinchException("Unexpected error calling Sinch SMS: " + ex.getMessage(), ex);
        }
    }

    /** Resilience4j fallback: circuit open or repeated failures. */

    public String sendSmsFallback(String mobile, String messageBody, String clientReference,
                                  String senderId, Throwable t) {
        log.error("Sinch SMS circuit-breaker fallback triggered for recipient={}: {}", mobile, t.getMessage());
        throw new SinchException("Sinch SMS circuit open — unable to send to " + mobile, t);
    }

    // ── Request / Response POJOs ──────────────────────────────────────────────

    @Data
    public static class SinchSmsRequest {
        @JsonProperty("to")               private List<String> to;
        @JsonProperty("body")             private String body;
        @JsonProperty("delivery_report")  private String deliveryReport;
        @JsonProperty("client_reference") private String clientReference;
        @JsonProperty("from")             private String from;
        @JsonProperty("callback_url")     private String callbackUrl;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class SinchSmsResponse {
        @JsonProperty("id")          private String id;
        @JsonProperty("type")        private String type;
        @JsonProperty("to")          private List<String> to;
        @JsonProperty("body")        private String body;
        @JsonProperty("created_at")  private String createdAt;
        @JsonProperty("modified_at") private String modifiedAt;
    }
}
