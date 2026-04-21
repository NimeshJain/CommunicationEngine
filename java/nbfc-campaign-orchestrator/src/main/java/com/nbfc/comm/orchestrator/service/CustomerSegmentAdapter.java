package com.nbfc.comm.orchestrator.service;

import com.nbfc.comm.orchestrator.domain.CustomerRecord;
import com.nbfc.comm.orchestrator.domain.SegmentSourceConfig;
import java.util.List;
import java.util.Map;

/**
 * Port (plug point) between the campaign engine and any customer data source.
 */
public interface CustomerSegmentAdapter {

    /**
     * Short identifier for this adapter — used in logs and metrics.
     */
    String getName();

    /**
     * Estimate the total number of customers in the segment.
     *
     * @param filters key-value segment criteria
     * @param config  optional dynamic config (if null, the adapter uses the current ACTIVE config)
     * @return approximate number of customers matching the filters
     */
    int estimateSegmentSize(Map<String, String> filters, SegmentSourceConfig config);

    /**
     * Fetch one page of customers matching the given segment filters.
     *
     * @param filters  key-value segment criteria
     * @param config   optional dynamic config (if null, uses ACTIVE)
     * @param page     zero-based page index
     * @param pageSize maximum records per page
     * @return ordered list of matching {@link CustomerRecord} objects
     */
    List<CustomerRecord> fetchCustomers(Map<String, String> filters, SegmentSourceConfig config, int page, int pageSize);

    // Default methods for backward compatibility or simple use cases
    default int estimateSegmentSize(Map<String, String> filters) {
        return estimateSegmentSize(filters, null);
    }

    default List<CustomerRecord> fetchCustomers(Map<String, String> filters, int page, int pageSize) {
        return fetchCustomers(filters, null, page, pageSize);
    }
}
