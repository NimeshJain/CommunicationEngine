package com.nbfc.comm.orchestrator.repository;

import com.nbfc.comm.orchestrator.domain.Campaign;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Spring Data JPA repository for {@link Campaign} entities.
 *
 * <p>Backed by PostgreSQL.  All finder methods run within a read-only transaction
 * when called from a {@code @Transactional(readOnly = true)} service method.
 */
@Repository
public interface CampaignRepository extends JpaRepository<Campaign, String> {

    /**
     * Find all campaigns in a given lifecycle status.
     *
     * @param status the status string (value of {@link com.nbfc.comm.orchestrator.domain.CampaignStatus#name()})
     * @return unordered list of matching campaigns
     */
    List<Campaign> findByStatus(String status);

    /**
     * Paginated list of all campaigns ordered newest-first.
     *
     * @param pageable pagination and sort parameters
     * @return one page of campaigns
     */
    Page<Campaign> findAllByOrderByCreatedAtDesc(Pageable pageable);

    /**
     * Bulk-increment the {@code totalSent} counter for a campaign.
     * Called after a batch of Kafka messages has been successfully produced.
     *
     * @param campaignId target campaign
     * @param delta      number to add to the current counter value
     */
    @Modifying
    @Query("UPDATE Campaign c SET c.totalSent = c.totalSent + :delta WHERE c.id = :campaignId")
    void incrementTotalSent(@Param("campaignId") String campaignId, @Param("delta") int delta);

    /**
     * Update just the status field of a campaign.
     *
     * @param campaignId target campaign
     * @param status     new status string
     */
    @Modifying
    @Query("UPDATE Campaign c SET c.status = :status WHERE c.id = :campaignId")
    void updateStatus(@Param("campaignId") String campaignId, @Param("status") String status);
}
