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

    private final List<CustomerSegmentAdapter> adapters;
    private final SegmentConfigService configService;

    /**
     * Resolves the active adapter based on database configuration or provided config.
     */
    private CustomerSegmentAdapter resolveAdapter(SegmentSourceConfig config) {
        String type = (config != null) ? config.getAdapterType() : configService.getActiveConfig().getAdapterType();
        return adapters.stream()
                .filter(a -> a.getName().equalsIgnoreCase(type))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("No adapter found for name: " + type));
    }

    public List<CustomerRecord> fetchCustomers(Map<String, String> segmentFilters,
                                               SegmentSourceConfig config,
                                               int page, int pageSize) {
        CustomerSegmentAdapter adapter = resolveAdapter(config);
        log.debug("[SEGMENT] fetchCustomers adapter={} page={} pageSize={} filters={}",
                adapter.getName(), page, pageSize, segmentFilters);
        return adapter.fetchCustomers(segmentFilters, config, page, pageSize);
    }

    public List<CustomerRecord> fetchCustomers(Map<String, String> segmentFilters, int page, int pageSize) {
        return fetchCustomers(segmentFilters, null, page, pageSize);
    }

    public int estimateSegmentSize(Map<String, String> segmentFilters, SegmentSourceConfig config) {
        CustomerSegmentAdapter adapter = resolveAdapter(config);
        log.debug("[SEGMENT] estimateSegmentSize adapter={} filters={}",
                adapter.getName(), segmentFilters);
        return adapter.estimateSegmentSize(segmentFilters, config);
    }

    public int estimateSegmentSize(Map<String, String> segmentFilters) {
        return estimateSegmentSize(segmentFilters, null);
    }

    public String getActiveAdapterName() {
        return resolveAdapter(null).getName();
    }
}
