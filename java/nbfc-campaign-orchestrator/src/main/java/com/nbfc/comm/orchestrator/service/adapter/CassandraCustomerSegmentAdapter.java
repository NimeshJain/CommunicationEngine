package com.nbfc.comm.orchestrator.service.adapter;

import com.nbfc.comm.orchestrator.domain.CustomerRecord;
import com.nbfc.comm.orchestrator.domain.SegmentSourceConfig;
import com.nbfc.comm.orchestrator.service.CustomerSegmentAdapter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * Production adapter for <strong>Apache Cassandra</strong>.
 * Requires implementation using CassandraOperations.
 */
@Slf4j
@Component
public class CassandraCustomerSegmentAdapter implements CustomerSegmentAdapter {

    @Override
    public String getName() { return "cassandra"; }

    @Override
    public int estimateSegmentSize(Map<String, String> filters, SegmentSourceConfig config) {
        log.warn("[CASSANDRA] estimateSegmentSize not yet implemented.");
        throw new UnsupportedOperationException("Cassandra adapter is not yet implemented.");
    }

    @Override
    public List<CustomerRecord> fetchCustomers(Map<String, String> filters, SegmentSourceConfig config, int page, int pageSize) {
        log.warn("[CASSANDRA] fetchCustomers not yet implemented.");
        throw new UnsupportedOperationException("Cassandra adapter is not yet implemented.");
    }
}
