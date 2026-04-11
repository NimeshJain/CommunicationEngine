package com.nbfc.comm.orchestrator.service;

import com.nbfc.comm.orchestrator.domain.CustomerRecord;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * Thin façade over the active {@link CustomerSegmentAdapter}.
 *
 * <p>All data-fetch logic lives inside the adapter implementation selected by
 * {@code customer-segment.adapter} in {@code application.yml}. This service merely
 * logs, delegates, and provides a stable internal API for
 * {@link CampaignOrchestratorService} to call without caring which backend is active.
 *
 * <h3>Available adapters</h3>
 * <ul>
 *   <li>{@code mock}       — in-memory deterministic data (default, for local dev)</li>
 *   <li>{@code postgresql} — PostgreSQL source database</li>
 *   <li>{@code mysql}      — MySQL source database</li>
 *   <li>{@code oracle}     — Oracle 12c+ source database</li>
 *   <li>{@code mongodb}    — MongoDB source collection</li>
 *   <li>{@code cassandra}  — Apache Cassandra source keyspace</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SegmentQueryService {

    private final CustomerSegmentAdapter adapter;

    /**
     * Fetch a page of customers matching the given segment filters.
     *
     * @param segmentFilters key-value filter criteria (may be empty — fetch all)
     * @param page           zero-based page index
     * @param pageSize       maximum number of records per page
     * @return list of matching {@link CustomerRecord}; empty signals end of data
     */
    public List<CustomerRecord> fetchCustomers(Map<String, String> segmentFilters,
                                               int page, int pageSize) {
        log.debug("[SEGMENT] fetchCustomers adapter={} page={} pageSize={} filters={}",
                adapter.getName(), page, pageSize, segmentFilters);
        return adapter.fetchCustomers(segmentFilters, page, pageSize);
    }

    /**
     * Estimate the total number of customers matching the segment filters
     * without fetching all rows. Used to populate {@code Campaign.estimatedReach}.
     *
     * @param segmentFilters key-value filter criteria
     * @return approximate count of customers in the segment
     */
    public int estimateSegmentSize(Map<String, String> segmentFilters) {
        log.debug("[SEGMENT] estimateSegmentSize adapter={} filters={}",
                adapter.getName(), segmentFilters);
        return adapter.estimateSegmentSize(segmentFilters);
    }

    /**
     * Returns the name of the currently active adapter (for admin / observability).
     */
    public String getActiveAdapterName() {
        return adapter.getName();
    }
}
