package com.nbfc.comm.orchestrator.service;

import com.nbfc.comm.orchestrator.domain.CustomerRecord;
import com.nbfc.comm.orchestrator.domain.SegmentSourceConfig;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * Thin façade over the dynamic collection of {@link CustomerSegmentAdapter} implementations.
 * Resolves the correct adapter at runtime based on the active configuration.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SegmentQueryService {

    private final List<CustomerSegmentAdapter> adapters;
    private final SegmentConfigService configService;

    public List<CustomerRecord> fetchCustomers(Map<String, String> segmentFilters, int page, int pageSize) {
        SegmentSourceConfig config = configService.getActiveConfig();
        CustomerSegmentAdapter adapter = getAdapter(config.getAdapterType());
        log.debug("[SEGMENT] fetchCustomers adapter={} page={} pageSize={}", 
                adapter.getName(), page, pageSize);
        return adapter.fetchCustomers(segmentFilters, config, page, pageSize);
    }

    public int estimateSegmentSize(Map<String, String> segmentFilters) {
        return estimateSegmentSize(segmentFilters, null);
    }

    /**
     * Overload for testing unsaved configurations during the admin "TEST" flow.
     */
    public int estimateSegmentSize(Map<String, String> segmentFilters, SegmentSourceConfig customConfig) {
        SegmentSourceConfig config = (customConfig != null) ? customConfig : configService.getActiveConfig();
        CustomerSegmentAdapter adapter = getAdapter(config.getAdapterType());
        log.debug("[SEGMENT] estimateSegmentSize adapter={} filters={}", adapter.getName(), segmentFilters);
        return adapter.estimateSegmentSize(segmentFilters, config);
    }

    public String getActiveAdapterName() {
        return configService.getActiveConfig().getAdapterType();
    }

    private CustomerSegmentAdapter getAdapter(String type) {
        return adapters.stream()
                .filter(a -> a.getName().equalsIgnoreCase(type))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No adapter found for type: " + type));
    }
}
