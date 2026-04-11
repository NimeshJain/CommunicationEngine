package com.nbfc.comm.router.repository;

import com.nbfc.comm.router.domain.NotificationLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Spring Data JPA repository for {@link NotificationLog} entities.
 */
@Repository
public interface NotificationLogRepository extends JpaRepository<NotificationLog, Long> {

    /**
     * Returns all log entries belonging to a campaign, ordered by {@code sentAt}
     * descending so the most recent attempts appear first.
     *
     * @param campaignId the campaign identifier
     * @return list of matching notification logs
     */
    List<NotificationLog> findByCampaignId(String campaignId);

    /**
     * Counts log entries for a campaign that have reached a specific status.
     * Used by the orchestrator to track campaign-level delivery progress.
     *
     * @param campaignId the campaign identifier
     * @param status     the status value to match (e.g. "DELIVERED", "FAILED")
     * @return count of matching records
     */
    long countByCampaignIdAndStatus(String campaignId, String status);

    /**
     * Finds the most recent log entry associated with a vendor-assigned message ID.
     * Used during DLR (delivery report) processing to correlate inbound callbacks.
     *
     * @param vendorMessageId the vendor batch/message ID
     * @return an {@link Optional} containing the log, or empty if not found
     */
    Optional<NotificationLog> findFirstByVendorMessageIdOrderByIdDesc(String vendorMessageId);

    /**
     * Updates the status of a notification log directly in the DB to avoid
     * a read-modify-write cycle when only the status field changes.
     *
     * @param vendorMessageId the vendor message ID to match
     * @param status          the new status value
     * @return number of rows updated
     */
    @Modifying
    @Query("UPDATE NotificationLog n SET n.status = :status WHERE n.vendorMessageId = :vendorMessageId")
    int updateStatusByVendorMessageId(
            @Param("vendorMessageId") String vendorMessageId,
            @Param("status") String status);
}
