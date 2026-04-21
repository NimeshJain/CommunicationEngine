package com.nbfc.comm.router.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nbfc.comm.router.adapter.email.SmtpEmailAdapter;
import com.nbfc.comm.router.adapter.ivr.IvrAdapter;
import com.nbfc.comm.router.adapter.sinch.SinchSmsAdapter;
import com.nbfc.comm.router.adapter.sinch.SinchWhatsAppAdapter;
import com.nbfc.comm.router.domain.NotificationEvent;
import com.nbfc.comm.router.domain.NotificationLog;
import com.nbfc.comm.router.repository.NotificationLogRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationRouterService {

    private final SinchSmsAdapter           smsAdapter;
    private final SinchWhatsAppAdapter      whatsAppAdapter;
    private final SmtpEmailAdapter          emailAdapter;
    private final IvrAdapter                ivrAdapter;
    private final NotificationLogRepository logRepo;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper              objectMapper;

    private static final String TOPIC_STATUS = "comm.notification.status";
    private static final String TOPIC_DLQ    = "comm.notification.dlq";

    // ── Kafka Consumer ─────────────────────────────────────────────────────

    @KafkaListener(
        topics   = "comm.notification.outbound",
        groupId  = "notification-router-group",
        concurrency = "10"
    )
    public void consumeOutbound(@Payload String message, Acknowledgment ack) {
        NotificationEvent event = null;
        try {
            event = objectMapper.readValue(message, NotificationEvent.class);

            if (event.isDryRun()) {
                log.info("[DRY_RUN] Skipping dispatch for customerId={} channel={}",
                    event.getCustomerId(), event.getChannel());
                logDelivery(event, "DRY_RUN", null);
                ack.acknowledge();
                return;
            }

            String vendorMessageId = dispatch(event);
            logDelivery(event, "SENT", vendorMessageId);
            publishStatus(event, "SENT", vendorMessageId);
            ack.acknowledge();

        } catch (Exception e) {
            log.error("[ROUTER_ERROR] Failed processing message: {}", e.getMessage(), e);
            if (event != null) {
                handleFailure(event, e);
            }
            ack.acknowledge(); // Acknowledge to prevent infinite requeue — DLQ handles retry
        }
    }

    // ── Channel Dispatch ───────────────────────────────────────────────────

    private String dispatch(NotificationEvent event) {
        return switch (event.getChannel().toLowerCase()) {
            case "sms"      -> sendSms(event);
            case "whatsapp" -> sendWhatsApp(event);
            case "email"    -> sendEmail(event);
            case "ivr"      -> sendIvr(event);
            default -> {
                log.warn("[ROUTER] Unsupported channel={} for customerId={} — skipping",
                    event.getChannel(), event.getCustomerId());
                yield "UNSUPPORTED_CHANNEL";
            }
        };
    }

    private String sendSms(NotificationEvent event) {
        String body = buildSmsBody(event);
        String clientReference = event.getEventId() != null ? event.getEventId() : UUID.randomUUID().toString();
        return smsAdapter.sendSms(event.getMobile(), body, clientReference, "NBFCIN");
    }

    private String sendWhatsApp(NotificationEvent event) {
        Map<String, String> params = event.getPersonalizationData() != null
            ? event.getPersonalizationData() : Map.of();
        String metadata = event.getEventId() != null ? event.getEventId() : UUID.randomUUID().toString();
        return whatsAppAdapter.sendWhatsApp(event.getMobile(), event.getTemplateId(), params, metadata);
    }

    private String sendEmail(NotificationEvent event) {
        if (event.getEmail() == null || event.getEmail().isBlank()) {
            log.warn("[ROUTER] Email channel requested but no email address for customerId={}",
                event.getCustomerId());
            return "NO_EMAIL_ADDRESS";
        }
        return emailAdapter.sendEmail(event);
    }

    private String sendIvr(NotificationEvent event) {
        if (event.getMobile() == null || event.getMobile().isBlank()) {
            log.warn("[ROUTER] IVR channel requested but no mobile number for customerId={}",
                event.getCustomerId());
            return "NO_MOBILE_NUMBER";
        }
        return ivrAdapter.makeCall(event);
    }

    // ── SMS Body Builder ───────────────────────────────────────────────────

    private String buildSmsBody(NotificationEvent event) {
        Map<String, String> vars = event.getPersonalizationData();
        if (vars == null || vars.isEmpty()) {
            return String.format("Dear Customer, this is a notification regarding your loan. Touchpoint: %s. -NBFC",
                event.getTouchpoint());
        }

        String emi        = vars.getOrDefault("emi_amount", "");
        String dueDate    = vars.getOrDefault("due_date", "");
        String loanId     = vars.getOrDefault("loan_id", "");
        String outstanding = vars.getOrDefault("outstanding_amount", "");

        return switch (event.getTouchpoint()) {
            case "EMI_REMINDER_7D", "EMI_REMINDER_3D", "EMI_REMINDER_1D" ->
                String.format("Dear Customer, your EMI of Rs.%s for Loan %s is due on %s. Please pay on time. -NBFCIN", emi, loanId, dueDate);
            case "EMI_DUE_TODAY" ->
                String.format("Dear Customer, your EMI of Rs.%s for Loan %s is due TODAY. Pay now to avoid penalty. -NBFCIN", emi, loanId);
            case "PAYMENT_RECEIVED" ->
                String.format("Dear Customer, payment of Rs.%s received for Loan %s. Outstanding: Rs.%s. -NBFCIN", emi, loanId, outstanding);
            case "PAYMENT_FAILED" ->
                String.format("Dear Customer, your payment for Loan %s failed. Please retry or contact us. -NBFCIN", loanId);
            case "OVERDUE_1_7DPD", "OVERDUE_8_30DPD", "OVERDUE_31_90DPD" ->
                String.format("Dear Customer, your Loan %s payment is overdue. Outstanding: Rs.%s. Please pay immediately. -NBFCIN", loanId, outstanding);
            case "NPA_CLASSIFICATION" ->
                String.format("Dear Customer, your Loan %s has been classified as NPA. Please contact us urgently. -NBFCIN", loanId);
            case "NOC_ISSUED" ->
                String.format("Dear Customer, NOC for Loan %s has been issued. Collect from your branch. -NBFCIN", loanId);
            default ->
                String.format("Dear Customer, important update regarding your Loan %s. Contact us for details. -NBFCIN", loanId);
        };
    }

    // ── Failure Handling ───────────────────────────────────────────────────

    private void handleFailure(NotificationEvent event, Exception cause) {
        log.warn("[DLQ] Sending to DLQ: eventId={} cause={}", event.getEventId(), cause.getMessage());
        try {
            String dlqPayload = objectMapper.writeValueAsString(Map.of(
                "original_event", event,
                "failure_reason", cause.getMessage(),
                "failed_at", LocalDateTime.now().toString()
            ));
            kafkaTemplate.send(TOPIC_DLQ, event.getCustomerId(), dlqPayload);
        } catch (JsonProcessingException e) {
            log.error("[DLQ] Failed to serialize DLQ event: {}", e.getMessage());
        }
        logDelivery(event, "FAILED", null);
    }

    // ── Status Publish ─────────────────────────────────────────────────────

    private void publishStatus(NotificationEvent event, String status, String vendorMessageId) {
        try {
            String payload = objectMapper.writeValueAsString(Map.of(
                "event_id",         event.getEventId() != null ? event.getEventId() : "",
                "campaign_id",      event.getCampaignId() != null ? event.getCampaignId() : "",
                "customer_id",      event.getCustomerId() != null ? event.getCustomerId() : "",
                "channel",          event.getChannel() != null ? event.getChannel() : "",
                "status",           status,
                "vendor_message_id", vendorMessageId != null ? vendorMessageId : "",
                "timestamp",        LocalDateTime.now().toString()
            ));
            kafkaTemplate.send(TOPIC_STATUS, event.getCustomerId(), payload);
        } catch (JsonProcessingException e) {
            log.error("[STATUS] Failed to publish status event: {}", e.getMessage());
        }
    }

    // ── Delivery Log ───────────────────────────────────────────────────────

    private void logDelivery(NotificationEvent event, String status, String vendorMessageId) {
        try {
            logRepo.save(NotificationLog.builder()
                .campaignId(event.getCampaignId())
                .customerId(event.getCustomerId())
                .loanId(event.getLoanId())
                .channel(event.getChannel())
                .touchpoint(event.getTouchpoint())
                .mobile(event.getMobile())
                .email(event.getEmail())
                .status(status)
                .vendorMessageId(vendorMessageId)
                .dryRun(event.isDryRun())
                .sentAt(LocalDateTime.now())
                .build());
        } catch (Exception e) {
            log.error("[LOG] Failed to persist notification log: {}", e.getMessage());
        }
    }
}
