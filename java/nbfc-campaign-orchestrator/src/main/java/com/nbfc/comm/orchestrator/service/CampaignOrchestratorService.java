package com.nbfc.comm.orchestrator.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nbfc.comm.orchestrator.domain.*;
import com.nbfc.comm.orchestrator.repository.CampaignRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class CampaignOrchestratorService {

    private final CampaignRepository      campaignRepository;
    private final SegmentQueryService      segmentQueryService;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final RedisTemplate<String, String> redisTemplate;
    private final ObjectMapper             objectMapper;

    /**
     * Self-reference injected lazily so that calls to {@link #fanOutAsync} go through
     * the Spring AOP proxy, allowing {@code @Async} to actually dispatch on a
     * background thread instead of running inline in the caller's transaction.
     */
    @Lazy
    @Autowired
    private CampaignOrchestratorService self;

    private static final String TOPIC_OUTBOUND       = "comm.notification.outbound";
    private static final String TOPIC_CAMPAIGN_STATUS = "comm.campaign.status";

    private static final Set<String> VALID_TOUCHPOINTS = Set.of(
        "EMI_REMINDER_7D", "EMI_REMINDER_3D", "EMI_REMINDER_1D",
        "EMI_DUE_TODAY", "PAYMENT_RECEIVED", "PAYMENT_FAILED",
        "OVERDUE_1_7DPD", "OVERDUE_8_30DPD", "OVERDUE_31_90DPD",
        "NPA_CLASSIFICATION", "SETTLEMENT_OTS",
        "PART_PREPAYMENT", "INTEREST_CERT", "INSURANCE_RENEWAL", "RATE_CHANGE",
        "FORECLOSURE_REQ", "NOC_ISSUED"
    );

    /**
     * Creates, persists, and queues a campaign for asynchronous fan-out.
     *
     * <p>Validates the request touchpoint, computes an estimated reach from segment filters,
     * saves campaign metadata, and initiates background fan-out processing.</p>
     *
     * @param request the campaign launch request containing touchpoint, channels, segment filters,
     *                content, execution and meta information
     * @return a CampaignResponse containing the created campaignId, status `QUEUED`, an informational
     *         message, the estimated reach, and the creation timestamp
     * @throws IllegalArgumentException if the request touchpoint is not one of the valid touchpoints
     */

    @Transactional
    public CampaignResponse launchCampaign(CampaignRequest request) {
        String touchpoint  = request.getTouchpoint();
        String campaignId  = request.getMeta() != null && request.getMeta().getCampaignId() != null
                             ? request.getMeta().getCampaignId()
                             : "CAMP-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

        log.info("[CAMPAIGN] Launching campaignId={} touchpoint={} dryRun={}",
            campaignId, touchpoint,
            request.getMeta() != null && Boolean.TRUE.equals(request.getMeta().getDryRun()));

        if (!VALID_TOUCHPOINTS.contains(touchpoint)) {
            throw new IllegalArgumentException("Unknown touchpoint: " + touchpoint
                + ". Valid values: " + VALID_TOUCHPOINTS);
        }

        int estimatedReach = segmentQueryService.estimateSegmentSize(toFilterMap(request.getSegmentFilters()));

        Campaign campaign = buildCampaign(campaignId, request, estimatedReach);
        campaignRepository.save(campaign);

        // Kick off async fan-out via self-proxy so @Async fires on a background thread
        self.fanOutAsync(campaignId, request);

        return CampaignResponse.builder()
            .campaignId(campaignId)
            .status(CampaignStatus.QUEUED.name())
            .message("Campaign queued. Fan-out in progress asynchronously.")
            .estimatedReach(estimatedReach)
            .createdAt(LocalDateTime.now().toString())
            .build();
    }

    /** Alias used by TestHarnessController. */
    public CampaignResponse createCampaign(CampaignRequest request) {
        return launchCampaign(request);
    }

    /**
     * Asynchronously resolves the campaign's target customers and publishes per-customer, per-channel notification events
     * while enforcing consent, Do-Not-Disturb, and idempotency constraints.
     *
     * <p>Updates campaign status to SEGMENT_RESOLVING, pages through matching customers, and for each eligible
     * customer-channel combination publishes a NotificationEvent (or simulates publish in dry-run). Marks idempotency
     * entries in Redis with a 24-hour TTL, increments sent counters as it progresses, and sets the campaign status to
     * COMPLETED on success or FAILED if an exception occurs.</p>
     *
     * @param campaignId the identifier of the campaign being processed
     * @param request the campaign request containing channels, segment filters, execution/meta flags, and content
     */

    @Async("campaignAsyncExecutor")
    @Transactional
    public void fanOutAsync(String campaignId, CampaignRequest request) {
        try {
            campaignRepository.updateStatus(campaignId, CampaignStatus.SEGMENT_RESOLVING.name());

            Map<String, String> filters = toFilterMap(request.getSegmentFilters());
            int page = 0;
            final int pageSize = 10_000;
            long totalDispatched = 0;

            List<CustomerRecord> customers;
            do {
                customers = segmentQueryService.fetchCustomers(filters, page, pageSize);
                if (customers.isEmpty()) break;

                for (CustomerRecord customer : customers) {
                    for (String channel : request.getChannels()) {
                        if (!hasConsent(customer, channel)) {
                            log.debug("[CONSENT] customerId={} channel={} skipped", customer.getCustomerId(), channel);
                            continue;
                        }
                        if (Boolean.TRUE.equals(customer.getIsDnd()) && "sms".equalsIgnoreCase(channel)) {
                            log.debug("[DND] customerId={} skipped for SMS", customer.getCustomerId());
                            continue;
                        }

                        // Idempotency check
                        String idempotencyKey = campaignId + ":" + customer.getCustomerId() + ":" + channel;
                        if (Boolean.TRUE.equals(redisTemplate.hasKey(idempotencyKey))) {
                            log.debug("[IDEMPOTENT] Skipping duplicate event key={}", idempotencyKey);
                            continue;
                        }

                        NotificationEvent event = buildEvent(campaignId, customer, channel, request);
                        publishEvent(event, request.getMeta() != null && Boolean.TRUE.equals(request.getMeta().getDryRun()));

                        redisTemplate.opsForValue().set(idempotencyKey, "1", Duration.ofHours(24));
                        totalDispatched++;
                    }
                }

                campaignRepository.incrementTotalSent(campaignId, (int) Math.min(totalDispatched, Integer.MAX_VALUE));
                page++;

            } while (customers.size() == pageSize);

            campaignRepository.updateStatus(campaignId, CampaignStatus.COMPLETED.name());
            log.info("[CAMPAIGN] campaignId={} completed. Total dispatched={}", campaignId, totalDispatched);

        } catch (Exception e) {
            log.error("[CAMPAIGN] campaignId={} fan-out failed: {}", campaignId, e.getMessage(), e);
            campaignRepository.updateStatus(campaignId, CampaignStatus.FAILED.name());
        }
    }

    // ── Pause / Resume ─────────────────────────────────────────────────────

    @Transactional
    public void pauseCampaign(String campaignId) {
        Campaign campaign = campaignRepository.findById(campaignId)
            .orElseThrow(() -> new NoSuchElementException("Campaign not found: " + campaignId));
        campaign.setStatus(CampaignStatus.PAUSED.name());
        campaignRepository.save(campaign);
        log.info("[CAMPAIGN] Paused campaignId={}", campaignId);
    }

    @Transactional
    public void resumeCampaign(String campaignId) {
        Campaign campaign = campaignRepository.findById(campaignId)
            .orElseThrow(() -> new NoSuchElementException("Campaign not found: " + campaignId));
        campaign.setStatus(CampaignStatus.IN_PROGRESS.name());
        campaignRepository.save(campaign);
        log.info("[CAMPAIGN] Resumed campaignId={}", campaignId);
    }

    // ── Helpers ────────────────────────────────────────────────────────────

    private NotificationEvent buildEvent(String campaignId, CustomerRecord customer,
                                          String channel, CampaignRequest request) {
        String language  = request.getContent() != null ? request.getContent().getLanguage() : "English";
        String touchpoint = request.getTouchpoint();
        String templateId = touchpoint + "_" + channel.toUpperCase() + "_" + language.toUpperCase();

        return NotificationEvent.builder()
            .campaignId(campaignId)
            .customerId(customer.getCustomerId())
            .loanId(customer.getActiveLoanId())
            .touchpoint(touchpoint)
            .channel(channel)
            .mobile(customer.getMobile())
            .email(customer.getEmail())
            .language(language)
            .templateId(templateId)
            .personalizationData(buildPersonalizationData(customer))
            .dryRun(request.getMeta() != null && Boolean.TRUE.equals(request.getMeta().getDryRun()))
            .priority(request.getExecution() != null ? request.getExecution().getPriority() : "MEDIUM")
            .retryAttempts(request.getExecution() != null && request.getExecution().getRetryAttempts() != null
                ? request.getExecution().getRetryAttempts() : 3)
            .eventTimestamp(Instant.now())
            .build();
    }

    private void publishEvent(NotificationEvent event, boolean dryRun) {
        if (dryRun) {
            log.info("[DRY_RUN] Would publish event for customerId={} channel={}", event.getCustomerId(), event.getChannel());
            return;
        }
        try {
            String payload = objectMapper.writeValueAsString(event);
            kafkaTemplate.send(TOPIC_OUTBOUND, event.getCustomerId(), payload);
        } catch (JsonProcessingException e) {
            log.error("[KAFKA] Failed to serialize event for customerId={}: {}", event.getCustomerId(), e.getMessage());
            throw new RuntimeException("Event serialization failed", e);
        }
    }

    /**
     * Builds a Campaign entity populated from the given request and campaignId.
     *
     * Populates identifier, routing, execution and metadata fields using values from
     * the request with sensible defaults when sub-objects or fields are missing:
     * - name: `meta.campaignName` or `campaignId`
     * - channelsJson: JSON-serialized `request.channels` (falls back to `"[]"` on serialization failure)
     * - segmentFiltersJson: JSON-serialized `request.segmentFilters` (falls back to `"{}"` on serialization failure)
     * - priority: lowercase `execution.priority` or `"medium"`
     * - language: `content.language` or `"English"`
     * - senderId: `content.senderId` or `"NBFCIN"`
     * - throttlePerHour: `execution.throttlePerHour` or `50000`
     * - retryAttempts: `execution.retryAttempts` or `3`
     * - dryRun: true only if `meta.dryRun` is true
     * - status: set to `QUEUED`
     * - initiatedBy: `meta.initiatedBy` or `"system"`
     * - estimatedReach: set to the provided value
     *
     * @param campaignId      the identifier to assign to the Campaign
     * @param request         the CampaignRequest containing channels, content, execution and meta information
     * @param estimatedReach  the estimated reach to store on the Campaign
     * @return                a new Campaign instance populated from the request and defaults
     */
    private Campaign buildCampaign(String campaignId, CampaignRequest request, int estimatedReach) {
        String channelsJson;
        String filtersJson;
        try {
            channelsJson = objectMapper.writeValueAsString(request.getChannels());
            filtersJson  = objectMapper.writeValueAsString(request.getSegmentFilters());
        } catch (JsonProcessingException e) {
            channelsJson = "[]";
            filtersJson  = "{}";
        }

        CampaignRequest.Execution exec    = request.getExecution();
        CampaignRequest.Content   content = request.getContent();
        CampaignRequest.Meta      meta    = request.getMeta();

        return Campaign.builder()
            .id(campaignId)
            .name(meta != null ? meta.getCampaignName() : campaignId)
            .touchpoint(request.getTouchpoint())
            .channelsJson(channelsJson)
            .segmentFiltersJson(filtersJson)
            .priority(exec != null && exec.getPriority() != null ? exec.getPriority().toLowerCase() : "medium")
            .language(content != null ? content.getLanguage() : "English")
            .senderId(content != null ? content.getSenderId() : "NBFCIN")
            .throttlePerHour(exec != null ? exec.getThrottlePerHour() : 50000)
            .retryAttempts(exec != null ? exec.getRetryAttempts() : 3)
            .dryRun(meta != null && Boolean.TRUE.equals(meta.getDryRun()))
            .status(CampaignStatus.QUEUED.name())
            .initiatedBy(meta != null ? meta.getInitiatedBy() : "system")
            .estimatedReach(estimatedReach)
            .build();
    }

    private Map<String, String> buildPersonalizationData(CustomerRecord c) {
        Map<String, String> data = new HashMap<>();
        if (c.getActiveLoanId() != null)        data.put("loan_id",            c.getActiveLoanId());
        if (c.getEmiAmount() != null)           data.put("emi_amount",         c.getEmiAmount().toPlainString());
        if (c.getNextDueDate() != null)         data.put("due_date",           c.getNextDueDate().toString());
        if (c.getOutstandingAmount() != null)   data.put("outstanding_amount", c.getOutstandingAmount().toPlainString());
        if (c.getCurrentDpd() != null)          data.put("dpd",                String.valueOf(c.getCurrentDpd()));
        if (c.getBranchCode() != null)          data.put("branch_code",        c.getBranchCode());
        return data;
    }

    private boolean hasConsent(CustomerRecord customer, String channel) {
        return switch (channel.toLowerCase()) {
            case "sms"       -> Boolean.TRUE.equals(customer.getSmsConsent());
            case "whatsapp"  -> Boolean.TRUE.equals(customer.getWhatsappConsent());
            case "email"     -> Boolean.TRUE.equals(customer.getEmailConsent());
            case "push"      -> Boolean.TRUE.equals(customer.getPushConsent());
            case "ivr"       -> Boolean.TRUE.equals(customer.getIvrConsent());
            default -> false;
        };
    }

    private Map<String, String> toFilterMap(CampaignRequest.SegmentFilters filters) {
        Map<String, String> map = new HashMap<>();
        if (filters == null) return map;
        if (filters.getProductType()  != null) map.put("product_type",  filters.getProductType());
        if (filters.getLoanStatus()   != null) map.put("loan_status",   filters.getLoanStatus());
        if (filters.getDpdBucket()    != null) map.put("dpd_bucket",    filters.getDpdBucket());
        if (filters.getGeography()    != null) map.put("geography",     filters.getGeography());
        if (filters.getBranch()       != null) map.put("branch",        filters.getBranch());
        if (filters.getRiskGrade()    != null) map.put("risk_grade",    filters.getRiskGrade());
        if (filters.getLoanAmount()   != null) map.put("loan_amount",   filters.getLoanAmount());
        if (filters.getCustomerType() != null) map.put("customer_type", filters.getCustomerType());
        return map;
    }
}
