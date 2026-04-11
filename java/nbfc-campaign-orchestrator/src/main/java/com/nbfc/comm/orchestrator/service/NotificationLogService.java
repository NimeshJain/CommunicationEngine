package com.nbfc.comm.orchestrator.service;

import com.nbfc.comm.orchestrator.domain.NotificationLog;
import com.nbfc.comm.orchestrator.repository.NotificationLogRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;

/**
 * Service layer wrapping {@link NotificationLogRepository}.
 *
 * <p>All write operations run in their own transaction to prevent a single
 * failed log-write from rolling back the surrounding fan-out logic.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationLogService {

    private final NotificationLogRepository notificationLogRepository;

    /**
     * Persist a single notification log entry.
     *
     * @param log the log entry to save
     * @return the saved entity with its generated primary key set
     */
    @Transactional
    public NotificationLog save(NotificationLog log) {
        return notificationLogRepository.save(log);
    }

    /**
     * Batch-save multiple notification log entries in a single transaction.
     * Prefer this over individual saves when processing a page of customers.
     *
     * @param logs the list of log entries to persist
     * @return saved entities with generated primary keys
     */
    @Transactional
    public List<NotificationLog> saveAll(List<NotificationLog> logs) {
        return notificationLogRepository.saveAll(logs);
    }

    /**
     * Return all notification log entries for a given campaign.
     *
     * @param campaignId the campaign identifier
     * @return list of log entries; empty list if none exist
     */
    @Transactional(readOnly = true)
    public List<NotificationLog> findByCampaignId(String campaignId) {
        return notificationLogRepository.findByCampaignId(campaignId);
    }

    /**
     * Count log entries for a campaign with a specific status.
     *
     * @param campaignId the campaign identifier
     * @param status     the status string (e.g. "SENT", "FAILED", "SKIPPED_DND")
     * @return count of matching entries
     */
    @Transactional(readOnly = true)
    public long countByStatus(String campaignId, String status) {
        return notificationLogRepository.countByCampaignIdAndStatus(campaignId, status);
    }

    /**
     * Produce a channel-level delivery summary for a campaign.
     *
     * <p>Returns a map of the form:
     * <pre>{@code { "sms::SENT" -> 1200, "sms::FAILED" -> 5, "whatsapp::SENT" -> 800 } }</pre>
     *
     * @param campaignId the campaign identifier
     * @return map with keys {@code "<channel>::<status>"} and counts as values
     */
    @Transactional(readOnly = true)
    public Map<String, Long> getChannelStatusSummary(String campaignId) {
        List<Object[]> rows = notificationLogRepository.channelStatusSummary(campaignId);
        Map<String, Long> summary = new LinkedHashMap<>();
        for (Object[] row : rows) {
            String key   = row[0] + "::" + row[1];
            Long   count = ((Number) row[2]).longValue();
            summary.put(key, count);
        }
        return summary;
    }
}
