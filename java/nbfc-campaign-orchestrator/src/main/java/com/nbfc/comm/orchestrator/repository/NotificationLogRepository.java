package com.nbfc.comm.orchestrator.repository;

import com.nbfc.comm.orchestrator.domain.NotificationLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Spring Data JPA repository for {@link NotificationLog} entities.
 *
 * <p>Used by {@link com.nbfc.comm.orchestrator.service.NotificationLogService}
 * to persist per-event audit records and to serve campaign-level delivery metrics.
 */
@Repository
public interface NotificationLogRepository extends JpaRepository<NotificationLog, Long> {

    /**
     * Retrieve all notification log entries belonging to a campaign.
     *
     * @param campaignId the campaign identifier
     * @return list of log entries, unordered
     */
    List<NotificationLog> findByCampaignId(String campaignId);

    /**
     * Count log entries for a campaign filtered by status.
     *
     * <p>Typical callers:
     * <ul>
     *   <li>{@code countByCampaignIdAndStatus(id, "SENT")} — sent counter</li>
     *   <li>{@code countByCampaignIdAndStatus(id, "FAILED")} — failure counter</li>
     *   <li>{@code countByCampaignIdAndStatus(id, "SKIPPED_DND")} — DND suppression count</li>
     * </ul>
     *
     * @param campaignId the campaign identifier
     * @param status     the status string to filter on
     * @return count of matching log entries
     */
    long countByCampaignIdAndStatus(String campaignId, String status);

    /**
     * Aggregate channel-level summary for a campaign.
     * Returns rows of {@code [channel, status, count]}.
     */
    @Query("""
            SELECT n.channel, n.status, COUNT(n)
            FROM NotificationLog n
            WHERE n.campaignId = :campaignId
            GROUP BY n.channel, n.status
            ORDER BY n.channel, n.status
            """)
    List<Object[]> channelStatusSummary(@Param("campaignId") String campaignId);
}
