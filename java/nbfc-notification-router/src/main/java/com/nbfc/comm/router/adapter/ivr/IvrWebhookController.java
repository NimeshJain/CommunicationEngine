package com.nbfc.comm.router.adapter.ivr;

import com.nbfc.comm.router.service.DeliveryStatusService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * REST controller that receives IVR call-status callbacks from Exotel.
 *
 * <p>Exotel posts a form-encoded (or JSON) payload to the configured
 * {@code callback_url} whenever a call status changes (answered, completed,
 * failed, busy, no-answer).  This controller normalises the Exotel status
 * vocabulary to the canonical NBFC statuses and delegates persistence and
 * Kafka publishing to {@link DeliveryStatusService}.
 *
 * <h3>Exotel callback fields used</h3>
 * <pre>
 *   CallSid           — Exotel call identifier (maps to vendor_message_id)
 *   Status            — in-progress | completed | failed | busy | no-answer
 *   To                — customer mobile dialled
 *   CallDuration      — total call duration in seconds
 *   RecordingUrl      — recording URL if enabled
 * </pre>
 *
 * <p>Endpoint: {@code POST /webhooks/ivr/callback}
 */
@Slf4j
@RestController
@RequestMapping("/webhooks/ivr")
@RequiredArgsConstructor
public class IvrWebhookController {

    private final DeliveryStatusService deliveryStatusService;

    /**
     * Receives a call-status update from Exotel.
     *
     * <p>Exotel may send the payload as {@code application/x-www-form-urlencoded}
     * or as a JSON body depending on the webhook configuration.  Both forms are
     * accepted here via {@code @RequestParam}.
     */
    @PostMapping("/callback")
    public ResponseEntity<Void> handleCallback(@RequestParam Map<String, String> params) {
        String callSid      = params.getOrDefault("CallSid",      "");
        String exotelStatus = params.getOrDefault("Status",       "");
        String mobile       = params.getOrDefault("To",           "");
        String duration     = params.getOrDefault("CallDuration", "");

        log.info("[IVR_CALLBACK] callSid={}, status={}, mobile={}, duration={}s",
                callSid, exotelStatus, mobile, duration);

        String canonicalStatus = mapStatus(exotelStatus);
        String failedReason    = canonicalStatus.equals("FAILED")
                ? "Exotel call status: " + exotelStatus : null;

        deliveryStatusService.processIvrCallback(callSid, canonicalStatus, mobile, failedReason);

        return ResponseEntity.ok().build();
    }

    // ── Status mapping ────────────────────────────────────────────────────────

    /**
     * Maps Exotel call status to NBFC canonical delivery status.
     *
     * <pre>
     *   Exotel "completed"  → DELIVERED  (call was answered and completed)
     *   Exotel "in-progress"→ SENT       (call is currently active)
     *   Exotel "busy"       → FAILED     (called party was busy)
     *   Exotel "no-answer"  → FAILED     (called party did not answer)
     *   Exotel "failed"     → FAILED     (network / operator failure)
     * </pre>
     */
    private String mapStatus(String exotelStatus) {
        return switch (exotelStatus.toLowerCase()) {
            case "completed"    -> "DELIVERED";
            case "in-progress"  -> "SENT";
            case "busy",
                 "no-answer",
                 "failed"       -> "FAILED";
            default -> {
                log.warn("[IVR_CALLBACK] Unknown Exotel status '{}' — treating as FAILED", exotelStatus);
                yield "FAILED";
            }
        };
    }
}
