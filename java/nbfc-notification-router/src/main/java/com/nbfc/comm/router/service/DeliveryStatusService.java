package com.nbfc.comm.router.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nbfc.comm.router.domain.NotificationLog;
import com.nbfc.comm.router.repository.NotificationLogRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Service responsible for updating delivery status in the database and
 * publishing status events to the Kafka {@code comm.notification.status} topic.
 *
 * <p>Called by {@link com.nbfc.comm.router.adapter.sinch.SinchWebhookController}
 * when Sinch posts an inbound DLR (SMS) or Conversation-API delivery event (WA).
 *
 * <p>The Kafka status event schema is intentionally minimal so that downstream
 * consumers (e.g. campaign tracker) can evolve independently:
 * <pre>{@code
 * {
 *   "vendorMessageId": "...",
 *   "status": "DELIVERED",
 *   "channel": "sms",
 *   "campaignId": "...",
 *   "customerId": "...",
 *   "updatedAt": "2024-01-15T10:30:00Z",
 *   "rawStatus": "Delivered"
 * }
 * }</pre>
 */
@Slf4j
@Service
public class DeliveryStatusService {

    /** Internal canonical status values. */
    public static final String STATUS_DELIVERED   = "DELIVERED";
    public static final String STATUS_FAILED      = "FAILED";
    public static final String STATUS_READ        = "READ";
    public static final String STATUS_UNDELIVERED = "UNDELIVERED";

    @Value("${kafka.topics.status}")
    private String statusTopic;

    private final NotificationLogRepository logRepository;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    public DeliveryStatusService(NotificationLogRepository logRepository,
                                  KafkaTemplate<String, String> kafkaTemplate,
                                  ObjectMapper objectMapper) {
        this.logRepository = logRepository;
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
    }

    // -----------------------------------------------------------------------
    // Public API
    // -----------------------------------------------------------------------

    /**
     * Processes an SMS delivery report from Sinch.
     *
     * <ol>
     *   <li>Looks up the {@link NotificationLog} by {@code vendorMessageId} (= Sinch batch ID).</li>
     *   <li>Maps the Sinch status string to an internal canonical status.</li>
     *   <li>Persists the updated status to PostgreSQL.</li>
     *   <li>Publishes a status event to Kafka.</li>
     * </ol>
     *
     * @param vendorMessageId Sinch batch ID from the DLR
     * @param rawStatus       raw Sinch status string (e.g. "Delivered", "Failed")
     * @param clientReference composite reference ({@code "eventId|dltTemplateId"})
     */
    @Transactional
    public void updateSmsStatus(String vendorMessageId, String rawStatus, String clientReference) {
        log.debug("Updating SMS status: vendorMessageId={}, rawStatus={}", vendorMessageId, rawStatus);

        String canonicalStatus = mapSmsStatus(rawStatus);
        Optional<NotificationLog> logOpt = logRepository
                .findFirstByVendorMessageIdOrderByIdDesc(vendorMessageId);

        if (logOpt.isEmpty()) {
            log.warn("No NotificationLog found for SMS vendorMessageId={}; skipping DB update", vendorMessageId);
            // Still publish to Kafka with available info so trackers can handle it
            publishStatusEvent(vendorMessageId, canonicalStatus, rawStatus, "sms",
                    null, null, clientReference);
            return;
        }

        NotificationLog notifLog = logOpt.get();
        notifLog.setStatus(canonicalStatus);
        logRepository.save(notifLog);

        log.info("SMS status updated: id={}, vendorMessageId={}, status={}",
                notifLog.getId(), vendorMessageId, canonicalStatus);

        publishStatusEvent(
                vendorMessageId,
                canonicalStatus,
                rawStatus,
                "sms",
                notifLog.getCampaignId(),
                notifLog.getCustomerId(),
                clientReference
        );
    }

    /**
     * Processes a WhatsApp delivery report from the Sinch Conversation API.
     *
     * @param messageId Sinch Conversation API message ID
     * @param rawStatus raw status string from Sinch (e.g. "DELIVERED", "FAILED")
     * @param metadata  opaque metadata from the original send request
     */
    @Transactional
    public void updateWhatsAppStatus(String messageId, String rawStatus, String metadata) {
        log.debug("Updating WA status: messageId={}, rawStatus={}", messageId, rawStatus);

        String canonicalStatus = mapWaStatus(rawStatus);
        Optional<NotificationLog> logOpt = logRepository
                .findFirstByVendorMessageIdOrderByIdDesc(messageId);

        if (logOpt.isEmpty()) {
            log.warn("No NotificationLog found for WA messageId={}; skipping DB update", messageId);
            publishStatusEvent(messageId, canonicalStatus, rawStatus, "whatsapp",
                    null, null, metadata);
            return;
        }

        NotificationLog notifLog = logOpt.get();
        notifLog.setStatus(canonicalStatus);
        logRepository.save(notifLog);

        log.info("WA status updated: id={}, messageId={}, status={}",
                notifLog.getId(), messageId, canonicalStatus);

        publishStatusEvent(
                messageId,
                canonicalStatus,
                rawStatus,
                "whatsapp",
                notifLog.getCampaignId(),
                notifLog.getCustomerId(),
                metadata
        );
    }

    /**
     * Processes an IVR call-status callback from Exotel.
     *
     * <p>The canonical status is already resolved by {@link com.nbfc.comm.router.adapter.ivr.IvrWebhookController};
     * this method handles DB update and Kafka publishing.
     *
     * @param callSid         Exotel CallSid (stored as {@code vendor_message_id})
     * @param canonicalStatus DELIVERED | SENT | FAILED
     * @param mobile          customer mobile that was dialled (for log lookup fallback)
     * @param failedReason    human-readable reason when status is FAILED, else null
     */
    @Transactional
    public void processIvrCallback(String callSid, String canonicalStatus,
                                   String mobile, String failedReason) {
        log.debug("Updating IVR status: callSid={}, status={}", callSid, canonicalStatus);

        Optional<NotificationLog> logOpt = logRepository
                .findFirstByVendorMessageIdOrderByIdDesc(callSid);

        if (logOpt.isEmpty()) {
            log.warn("No NotificationLog found for IVR callSid={}; skipping DB update", callSid);
            publishStatusEvent(callSid, canonicalStatus, canonicalStatus, "ivr",
                    null, null, mobile);
            return;
        }

        NotificationLog notifLog = logOpt.get();
        notifLog.setStatus(canonicalStatus);
        if (failedReason != null) {
            notifLog.setFailedReason(failedReason);
        }
        logRepository.save(notifLog);

        log.info("IVR status updated: id={}, callSid={}, status={}",
                notifLog.getId(), callSid, canonicalStatus);

        publishStatusEvent(
                callSid,
                canonicalStatus,
                canonicalStatus,
                "ivr",
                notifLog.getCampaignId(),
                notifLog.getCustomerId(),
                mobile
        );
    }

    // -----------------------------------------------------------------------
    // Internals
    // -----------------------------------------------------------------------

    /**
     * Maps Sinch XMS status strings to internal canonical values.
     *
     * <p>Sinch status reference:
     * <ul>
     *   <li>Delivered — terminal success</li>
     *   <li>Failed     — terminal failure</li>
     *   <li>Rejected   — terminal failure (rejected by network)</li>
     *   <li>Queued     — in-transit, non-terminal</li>
     * </ul>
     */
    private String mapSmsStatus(String rawStatus) {
        if (rawStatus == null) return STATUS_UNDELIVERED;
        return switch (rawStatus.toLowerCase()) {
            case "delivered"         -> STATUS_DELIVERED;
            case "failed", "rejected"-> STATUS_FAILED;
            default                  -> STATUS_UNDELIVERED;
        };
    }

    /**
     * Maps Sinch Conversation API WA status strings to internal canonical values.
     */
    private String mapWaStatus(String rawStatus) {
        if (rawStatus == null) return STATUS_UNDELIVERED;
        return switch (rawStatus.toUpperCase()) {
            case "DELIVERED"                     -> STATUS_DELIVERED;
            case "READ"                          -> STATUS_READ;
            case "FAILED", "DELIVERY_FAILED"     -> STATUS_FAILED;
            default                              -> STATUS_UNDELIVERED;
        };
    }

    /**
     * Publishes a notification status event to the Kafka status topic.
     *
     * @param vendorMessageId Sinch message/batch ID
     * @param canonicalStatus internal status (DELIVERED / FAILED / etc.)
     * @param rawStatus       original vendor status string
     * @param channel         delivery channel ("sms" or "whatsapp")
     * @param campaignId      campaign identifier (may be null)
     * @param customerId      customer identifier (may be null)
     * @param reference       client reference / metadata string
     */
    private void publishStatusEvent(String vendorMessageId, String canonicalStatus,
                                     String rawStatus, String channel,
                                     String campaignId, String customerId,
                                     String reference) {
        try {
            Map<String, Object> event = new HashMap<>();
            event.put("vendorMessageId", vendorMessageId);
            event.put("status",          canonicalStatus);
            event.put("channel",         channel);
            event.put("campaignId",      campaignId);
            event.put("customerId",      customerId);
            event.put("updatedAt",       Instant.now().toString());
            event.put("rawStatus",       rawStatus);
            event.put("reference",       reference);

            String json = objectMapper.writeValueAsString(event);
            kafkaTemplate.send(statusTopic, vendorMessageId, json)
                    .whenComplete((result, ex) -> {
                        if (ex != null) {
                            log.error("Failed to publish status event for vendorMessageId={}: {}",
                                    vendorMessageId, ex.getMessage());
                        } else {
                            log.debug("Status event published: topic={}, vendorMessageId={}",
                                    statusTopic, vendorMessageId);
                        }
                    });

        } catch (JsonProcessingException ex) {
            log.error("Failed to serialize status event for vendorMessageId={}: {}",
                    vendorMessageId, ex.getMessage());
        }
    }
}
