package com.nbfc.comm.orchestrator.service;

import com.nbfc.comm.orchestrator.domain.CustomerRecord;

import java.util.List;
import java.util.Map;

/**
 * Port (plug point) between the campaign engine and any customer data source.
 *
 * <p>Implement this interface to connect the orchestrator to any eligible-customer
 * pool — Cassandra, PostgreSQL, REST API, flat file, etc.  Switch implementations
 * via the {@code customer-segment.adapter} property in {@code application.yml}.
 *
 * <h3>Available implementations</h3>
 * <ul>
 *   <li>{@code mock}     — deterministic in-memory data (default, for local dev)</li>
 *   <li>{@code cassandra} — Apache Cassandra (production: 20M customer keyspace)</li>
 *   <li>{@code rest-api} — external eligibility API (partner / bureau / LMS)</li>
 * </ul>
 *
 * <h3>Adding a new adapter</h3>
 * <ol>
 *   <li>Create a class in {@code service/adapter/} that implements this interface.</li>
 *   <li>Annotate it with {@code @Component} and
 *       {@code @ConditionalOnProperty(name="customer-segment.adapter", havingValue="<your-name>")}.</li>
 *   <li>Set {@code customer-segment.adapter: <your-name>} in {@code application.yml}.</li>
 * </ol>
 */
public interface CustomerSegmentAdapter {

    /**
     * Short identifier for this adapter — used in logs and metrics.
     *
     * @return adapter name, e.g. "mock", "cassandra", "rest-api"
     */
    String getName();

    /**
     * Estimate the total number of customers in the segment without fetching all rows.
     *
     * <p>Used to populate {@code Campaign.estimatedReach} before fan-out starts.
     * May return an approximate count — exact accuracy is not required.
     *
     * @param filters key-value segment criteria (may be empty, meaning "all customers")
     * @return approximate number of customers matching the filters
     */
    int estimateSegmentSize(Map<String, String> filters);

    /**
     * Fetch one page of customers whose profile matches the given segment filters.
     *
     * <p>Pagination is zero-indexed: {@code page=0} is the first page.
     * Return an empty list to signal end-of-data so the fan-out loop terminates.
     *
     * @param filters  key-value segment criteria (may be empty)
     * @param page     zero-based page index
     * @param pageSize maximum records per page
     * @return ordered list of matching {@link CustomerRecord} objects; empty = no more data
     */
    List<CustomerRecord> fetchCustomers(Map<String, String> filters, int page, int pageSize);
}
