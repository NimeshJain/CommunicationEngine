package com.nbfc.comm.router.adapter.sinch;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.nbfc.comm.router.service.DeliveryStatusService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * REST controller that handles inbound delivery-status webhooks from Sinch.
 *
 * <p>Two webhook routes are exposed:
 * <ul>
 *   <li>{@code POST /webhooks/sinch/sms} — Sinch XMS Delivery Reports (DLRs)</li>
 *   <li>{@code POST /webhooks/sinch/wa}  — Sinch Conversation API delivery events</li>
 * </ul>
 *
 * <p>Both endpoints always return HTTP 200 immediately after parsing so that
 * Sinch does not retry the webhook. Status updates are processed asynchronously
 * via {@link DeliveryStatusService}.
 */
@Slf4j
@RestController
@RequestMapping("/webhooks/sinch")
@Tag(name = "Sinch Webhooks", description = "Inbound delivery-status callbacks from Sinch (called by Sinch, not by your app)")
public class SinchWebhookController {

    private final DeliveryStatusService deliveryStatusService;

    public SinchWebhookController(DeliveryStatusService deliveryStatusService) {
        this.deliveryStatusService = deliveryStatusService;
    }

    // -----------------------------------------------------------------------
    // SMS DLR
    // -----------------------------------------------------------------------

    /**
     * Handles Sinch XMS per-recipient delivery reports.
     *
     * <p>Expected payload structure:
     * <pre>{@code
     * {
     *   "type": "delivery_report_sms",
     *   "statuses": [
     *     {
     *       "id": "<batch-id>",
     *       "status": "Delivered",
     *       "code": 0,
     *       "client_reference": "<eventId>|<dltTemplateId>",
     *       "applied_originator": "+1234567890",
     *       "at": "2024-01-15T10:30:00Z"
     *     }
     *   ]
     * }
     * }</pre>
     *
     * @param payload deserialized DLR payload from Sinch
     * @return HTTP 200 OK
     */
    @Operation(summary = "SMS Delivery Report", description = "Sinch XMS DLR callback. Sinch calls this; returns 200 immediately to suppress retries.")
    @PostMapping("/sms")
    public ResponseEntity<Void> handleSmsDlr(@RequestBody SmsDlrPayload payload) {
        if (payload == null || payload.getStatuses() == null) {
            log.warn("Received empty/null SMS DLR payload — ignoring");
            return ResponseEntity.ok().build();
        }

        for (SmsDlrStatus dlr : payload.getStatuses()) {
            try {
                log.debug("Processing SMS DLR: batchId={}, status={}, clientRef={}",
                        dlr.getId(), dlr.getStatus(), dlr.getClientReference());

                // client_reference format: "eventId|dltTemplateId"
                String eventId = extractEventId(dlr.getClientReference());

                deliveryStatusService.updateSmsStatus(
                        dlr.getId(),
                        dlr.getStatus(),
                        dlr.getClientReference()
                );
            } catch (Exception ex) {
                log.error("Error processing SMS DLR for batchId={}: {}", dlr.getId(), ex.getMessage(), ex);
                // Still return 200 so Sinch does not retry; failures are logged
            }
        }

        return ResponseEntity.ok().build();
    }

    // -----------------------------------------------------------------------
    // WhatsApp Conversation API webhook
    // -----------------------------------------------------------------------

    /**
     * Handles Sinch Conversation API delivery events for WhatsApp.
     *
     * <p>Expected payload structure (MESSAGE_DELIVERY trigger):
     * <pre>{@code
     * {
     *   "trigger": "MESSAGE_DELIVERY",
     *   "app_id": "...",
     *   "message_delivery_report": {
     *     "message_id": "01HXXX...",
     *     "status": "DELIVERED",
     *     "message_metadata": "<eventId>"
     *   }
     * }
     * }</pre>
     *
     * <p>Non-delivery triggers (e.g. INBOUND_MESSAGE) are silently acknowledged.
     *
     * @param payload deserialized Sinch Conversation API webhook payload
     * @return HTTP 200 OK
     */
    @Operation(summary = "WhatsApp Delivery Event", description = "Sinch Conversation API delivery callback. Only MESSAGE_DELIVERY triggers are processed.")
    @PostMapping("/wa")
    public ResponseEntity<Void> handleWhatsAppWebhook(@RequestBody WaWebhookPayload payload) {
        if (payload == null) {
            log.warn("Received null WhatsApp webhook payload — ignoring");
            return ResponseEntity.ok().build();
        }

        if (!"MESSAGE_DELIVERY".equalsIgnoreCase(payload.getTrigger())) {
            log.debug("Ignoring non-delivery WA webhook trigger: {}", payload.getTrigger());
            return ResponseEntity.ok().build();
        }

        WaDeliveryReport report = payload.getMessageDeliveryReport();
        if (report == null) {
            log.warn("MESSAGE_DELIVERY webhook missing message_delivery_report — ignoring");
            return ResponseEntity.ok().build();
        }

        try {
            log.debug("Processing WA delivery report: messageId={}, status={}, metadata={}",
                    report.getMessageId(), report.getStatus(), report.getMessageMetadata());

            deliveryStatusService.updateWhatsAppStatus(
                    report.getMessageId(),
                    report.getStatus(),
                    report.getMessageMetadata()
            );
        } catch (Exception ex) {
            log.error("Error processing WA delivery report for messageId={}: {}",
                    report.getMessageId(), ex.getMessage(), ex);
        }

        return ResponseEntity.ok().build();
    }

    // -----------------------------------------------------------------------
    // Helpers
    // -----------------------------------------------------------------------

    /**
     * Extracts the event ID from the composite client reference string.
     * Expected format: {@code "<eventId>|<dltTemplateId>"}.
     *
     * @param clientReference the raw client_reference value from the DLR
     * @return the event ID portion, or the full string if the separator is absent
     */
    private String extractEventId(String clientReference) {
        if (clientReference == null) return null;
        int idx = clientReference.indexOf('|');
        return idx >= 0 ? clientReference.substring(0, idx) : clientReference;
    }

    // -----------------------------------------------------------------------
    // Request / Response POJOs — SMS
    // -----------------------------------------------------------------------

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class SmsDlrPayload {

        @JsonProperty("type")
        private String type;

        @JsonProperty("statuses")
        private List<SmsDlrStatus> statuses;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class SmsDlrStatus {

        /** Sinch batch ID. */
        @JsonProperty("id")
        private String id;

        /** Delivery status: Delivered, Failed, Queued, etc. */
        @JsonProperty("status")
        private String status;

        /** Sinch status code (0 = success). */
        @JsonProperty("code")
        private int code;

        /** Echoed from the original batch request. */
        @JsonProperty("client_reference")
        private String clientReference;

        /** Sender ID actually used by Sinch. */
        @JsonProperty("applied_originator")
        private String appliedOriginator;

        /** ISO-8601 timestamp of the status event. */
        @JsonProperty("at")
        private String at;
    }

    // -----------------------------------------------------------------------
    // Request / Response POJOs — WhatsApp
    // -----------------------------------------------------------------------

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class WaWebhookPayload {

        @JsonProperty("trigger")
        private String trigger;

        @JsonProperty("app_id")
        private String appId;

        @JsonProperty("message_delivery_report")
        private WaDeliveryReport messageDeliveryReport;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class WaDeliveryReport {

        @JsonProperty("message_id")
        private String messageId;

        /** Delivery status: DELIVERED, READ, FAILED, QUEUED_ON_CHANNEL, etc. */
        @JsonProperty("status")
        private String status;

        /** Opaque string from the original send request (contains the event ID). */
        @JsonProperty("message_metadata")
        private String messageMetadata;
    }
}
