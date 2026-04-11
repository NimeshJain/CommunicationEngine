package com.nbfc.comm.router.adapter.sinch;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.ObjectMapper;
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
 * <p>Each call is protected by a Resilience4j circuit breaker named
 * {@code sinch-sms}.  When the breaker is open, the caller receives a
 * {@link SinchException} immediately without making a remote call.
 *
 * <p>The adapter always sets {@code delivery_report=per_recipient} so that
 * Sinch posts a DLR to the configured callback URL for each recipient.
 */
@Slf4j
@Service
public class SinchSmsAdapter {

    @Value("${sinch.sms.service-plan-id}")
    private String servicePlanId;

    @Value("${sinch.sms.api-token}")
    private String apiToken;

    @Value("${sinch.sms.base-url}")
    private String baseUrl;

    @Value("${sinch.sms.callback-url}")
    private String callbackUrl;

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    public SinchSmsAdapter(RestTemplate restTemplate, ObjectMapper objectMapper) {
        this.restTemplate = restTemplate;
        this.objectMapper = objectMapper;
    }

    // -----------------------------------------------------------------------
    // Public API
    // -----------------------------------------------------------------------

    /**
     * Sends a single SMS via the Sinch XMS batch endpoint.
     *
     * @param mobile          recipient mobile in E.164 format
     * @param messageBody     the fully resolved SMS text
     * @param clientReference opaque reference returned in the DLR callback
     *                        (format: {@code "eventId|dltTemplateId"})
     * @param senderId        alphanumeric sender ID or short-code
     * @return Sinch batch ID for DLR correlation
     * @throws SinchException if the API returns a non-2xx response
     */
    @CircuitBreaker(name = "sinch-sms", fallbackMethod = "sendSmsFallback")
    public String sendSms(String mobile, String messageBody, String clientReference, String senderId) {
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
                    url,
                    HttpMethod.POST,
                    requestEntity,
                    SinchSmsResponse.class
            );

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

    /**
     * Fallback invoked by Resilience4j when the {@code sinch-sms} circuit is
     * open or a call fails and no retry policy catches it.
     */
    @SuppressWarnings("unused")
    public String sendSmsFallback(String mobile, String messageBody, String clientReference,
                                  String senderId, Throwable t) {
        log.error("Sinch SMS circuit-breaker fallback triggered for recipient={}: {}", mobile, t.getMessage());
        throw new SinchException("Sinch SMS circuit open — unable to send to " + mobile, t);
    }

    // -----------------------------------------------------------------------
    // Request / Response POJOs
    // -----------------------------------------------------------------------

    /**
     * JSON request body for the Sinch XMS {@code POST /batches} endpoint.
     */
    @Data
    public static class SinchSmsRequest {

        /** List of recipient MSISDNs in E.164 format. */
        @JsonProperty("to")
        private List<String> to;

        /** Message text. */
        @JsonProperty("body")
        private String body;

        /**
         * Delivery report granularity.  Use {@code "per_recipient"} to receive
         * one DLR per number in the batch.
         */
        @JsonProperty("delivery_report")
        private String deliveryReport;

        /**
         * Opaque string echoed back in the DLR webhook.  Used to correlate the
         * DLR with the originating notification event.
         */
        @JsonProperty("client_reference")
        private String clientReference;

        /** Sender ID (alphanumeric or short-code). */
        @JsonProperty("from")
        private String from;

        /** Override callback URL for this batch. */
        @JsonProperty("callback_url")
        private String callbackUrl;
    }

    /**
     * Minimal JSON response from the Sinch XMS batch creation endpoint.
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class SinchSmsResponse {

        /** Sinch-assigned batch identifier. */
        @JsonProperty("id")
        private String id;

        @JsonProperty("type")
        private String type;

        @JsonProperty("to")
        private List<String> to;

        @JsonProperty("body")
        private String body;

        @JsonProperty("created_at")
        private String createdAt;

        @JsonProperty("modified_at")
        private String modifiedAt;
    }
}
