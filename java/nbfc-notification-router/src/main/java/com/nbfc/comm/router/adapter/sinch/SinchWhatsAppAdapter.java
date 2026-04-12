package com.nbfc.comm.router.adapter.sinch;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.nbfc.comm.router.service.ChannelConfigCacheService;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

/**
 * Adapter that sends WhatsApp messages via the Sinch Conversation API (v1).
 *
 * <h3>Configuration precedence</h3>
 * <ol>
 *   <li>DB {@code channel_configs} row for channel {@code "whatsapp"}
 *       (keys: {@code project_id}, {@code app_id}, {@code base_url})</li>
 *   <li>YAML {@code sinch.wa.*} properties (static fallback for local dev)</li>
 * </ol>
 *
 * <p>Authentication is OAuth2; a fresh bearer token is obtained from
 * {@link SinchTokenService} (which also reads credentials from the config cache).
 *
 * <p>Each call is protected by the {@code sinch-wa} Resilience4j circuit breaker.
 */
@Slf4j
@Service
public class SinchWhatsAppAdapter {

    // YAML fallbacks
    @Value("${sinch.wa.project-id:}")
    private String fallbackProjectId;

    @Value("${sinch.wa.app-id:}")
    private String fallbackAppId;

    @Value("${sinch.wa.base-url:https://us.conversation.api.sinch.com/v1}")
    private String fallbackBaseUrl;

    private final RestTemplate              restTemplate;
    private final ObjectMapper              objectMapper;
    private final SinchTokenService         tokenService;
    private final ChannelConfigCacheService configCache;

    public SinchWhatsAppAdapter(RestTemplate restTemplate,
                                 ObjectMapper objectMapper,
                                 SinchTokenService tokenService,
                                 ChannelConfigCacheService configCache) {
        this.restTemplate  = restTemplate;
        this.objectMapper  = objectMapper;
        this.tokenService  = tokenService;
        this.configCache   = configCache;
    }

    // ── Public API ────────────────────────────────────────────────────────────

    /**
     * Sends a WhatsApp template message via the Sinch Conversation API.
     *
     * @param mobile          recipient mobile in E.164 format (no leading +)
     * @param templateId      WhatsApp template name registered with Sinch
     * @param params          key-value map of template parameter substitutions
     * @param messageMetadata opaque metadata string echoed in delivery webhooks
     * @return Sinch {@code message_id} returned by the API
     * @throws SinchException on any API or network failure
     */
    @CircuitBreaker(name = "sinch-wa", fallbackMethod = "sendWhatsAppFallback")
    public String sendWhatsApp(String mobile, String templateId,
                               Map<String, String> params, String messageMetadata) {
        String projectId = configCache.getString("whatsapp", "project_id", fallbackProjectId);
        String appId     = configCache.getString("whatsapp", "app_id",     fallbackAppId);
        String baseUrl   = configCache.getString("whatsapp", "base_url",   fallbackBaseUrl);

        String url = baseUrl + "/projects/" + projectId + "/messages:send";
        log.debug("Sending WhatsApp via Sinch Conversation API: url={}, recipient={}, template={}",
                url, mobile, templateId);

        String token  = tokenService.getAccessToken();
        String payload = buildPayload(appId, mobile, templateId, params, messageMetadata);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(token);

        HttpEntity<String> requestEntity = new HttpEntity<>(payload, headers);

        try {
            ResponseEntity<String> response = restTemplate.exchange(
                    url, HttpMethod.POST, requestEntity, String.class);

            if (!response.getStatusCode().is2xxSuccessful() || response.getBody() == null) {
                throw new SinchException("Sinch WA API returned HTTP " + response.getStatusCode()
                        + " for recipient=" + mobile);
            }

            JsonNode root      = objectMapper.readTree(response.getBody());
            String   messageId = root.path("message_id").asText(null);
            if (messageId == null || messageId.isBlank()) {
                throw new SinchException("Sinch WA API response missing message_id for recipient=" + mobile);
            }

            log.info("WhatsApp message dispatched via Sinch: messageId={}, recipient={}", messageId, mobile);
            return messageId;

        } catch (HttpClientErrorException | HttpServerErrorException ex) {
            log.error("Sinch WA API HTTP error: status={}, body={}", ex.getStatusCode(),
                    ex.getResponseBodyAsString());
            throw new SinchException("Sinch WA API error: " + ex.getStatusCode()
                    + " — " + ex.getResponseBodyAsString(), ex);
        } catch (SinchException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("Unexpected error calling Sinch WA API for recipient={}", mobile, ex);
            throw new SinchException("Unexpected error calling Sinch WA: " + ex.getMessage(), ex);
        }
    }

    /** Resilience4j fallback. */

    public String sendWhatsAppFallback(String mobile, String templateId,
                                       Map<String, String> params, String messageMetadata,
                                       Throwable t) {
        log.error("Sinch WA circuit-breaker fallback triggered for recipient={}: {}", mobile, t.getMessage());
        throw new SinchException("Sinch WA circuit open — unable to send to " + mobile, t);
    }

    // ── Payload builder ───────────────────────────────────────────────────────

    private String buildPayload(String appId, String mobile, String templateId,
                                Map<String, String> params, String messageMetadata) {
        try {
            ObjectNode root = objectMapper.createObjectNode();
            root.put("app_id", appId);

            ObjectNode channelIdentity = objectMapper.createObjectNode();
            channelIdentity.put("channel", "WHATSAPP");
            channelIdentity.put("identity", mobile);

            ArrayNode identities = objectMapper.createArrayNode();
            identities.add(channelIdentity);

            ObjectNode identifiedBy = objectMapper.createObjectNode();
            identifiedBy.set("channel_identities", identities);

            ObjectNode recipient = objectMapper.createObjectNode();
            recipient.set("identified_by", identifiedBy);
            root.set("recipient", recipient);

            ObjectNode whatsappBlock = objectMapper.createObjectNode();
            whatsappBlock.put("template_id", templateId);
            whatsappBlock.put("language_code", "en");

            if (params != null && !params.isEmpty()) {
                ObjectNode parametersNode = objectMapper.createObjectNode();
                params.forEach(parametersNode::put);
                whatsappBlock.set("parameters", parametersNode);
            }

            ObjectNode channelTemplate = objectMapper.createObjectNode();
            channelTemplate.set("WHATSAPP", whatsappBlock);

            ObjectNode templateMessage = objectMapper.createObjectNode();
            templateMessage.set("channel_template", channelTemplate);

            ObjectNode message = objectMapper.createObjectNode();
            message.set("template_message", templateMessage);
            root.set("message", message);

            if (messageMetadata != null) {
                root.put("message_metadata", messageMetadata);
            }

            return objectMapper.writeValueAsString(root);

        } catch (Exception ex) {
            throw new SinchException("Failed to build Sinch WA payload: " + ex.getMessage(), ex);
        }
    }
}
