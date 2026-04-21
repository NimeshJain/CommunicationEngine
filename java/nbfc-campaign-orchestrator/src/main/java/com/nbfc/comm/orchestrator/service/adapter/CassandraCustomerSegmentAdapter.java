package com.nbfc.comm.orchestrator.service.adapter;

import com.nbfc.comm.orchestrator.domain.CustomerRecord;
import com.nbfc.comm.orchestrator.domain.SegmentSourceConfig;
import com.nbfc.comm.orchestrator.service.CustomerSegmentAdapter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
<<<<<<< HEAD
 * Production adapter for <strong>Apache Cassandra</strong>.
 * Requires implementation using CassandraOperations.
=======
 * Production adapter that reads eligible customers from the Apache Cassandra
 * {@code nbfc_customers} keyspace.
 *
 * <p>Activate via {@code application.yml}:
 * <pre>
 * customer-segment:
 *   adapter: cassandra
 * </pre>
 *
 * <h3>Cassandra schema expected</h3>
 * <pre>
 * CREATE TABLE nbfc_customers.customers (
 *     customer_id       TEXT    PRIMARY KEY,
 *     mobile            TEXT,
 *     email             TEXT,
 *     active_loan_id    TEXT,
 *     emi_amount        DECIMAL,
 *     next_due_date     DATE,
 *     outstanding_amt   DECIMAL,
 *     current_dpd       INT,
 *     sms_consent       BOOLEAN,
 *     wa_consent        BOOLEAN,
 *     email_consent     BOOLEAN,
 *     push_consent      BOOLEAN,
 *     is_dnd            BOOLEAN,
 *     device_token      TEXT,
 *     risk_grade        TEXT,
 *     branch_code       TEXT,
 *     product_type      TEXT,
 *     loan_status       TEXT,
 *     geography         TEXT
 * );
 *
 * -- Secondary index or materialized views for filter dimensions:
 * CREATE INDEX ON nbfc_customers.customers (loan_status);
 * CREATE INDEX ON nbfc_customers.customers (geography);
 * CREATE INDEX ON nbfc_customers.customers (product_type);
 * </pre>
 *
 * <h3>Pagination strategy</h3>
 * Uses Cassandra driver token-range paging so the fan-out loop never loads all
 * 20M rows into memory.  Each {@link #fetchCustomers} call advances the paging
 * state by one page of {@code pageSize} rows.
 *
 * <h3>Note — wire up before going live</h3>
 * <ol>
 *   <li>Inject {@code CassandraOperations} or a Spring Data Cassandra repository.</li>
 *   <li>Build a CQL SELECT with ALLOW FILTERING or materialized views keyed on the
 *       most selective segment dimension (e.g. {@code loan_status}, {@code geography}).</li>
 *   <li>Map each {@code Row} to {@link CustomerRecord} using the helper below.</li>
 *   <li>Implement {@link #estimateSegmentSize} using a pre-computed count kept in
 *       Redis or a Cassandra summary table — avoid full-table COUNT queries.</li>
 * </ol>
>>>>>>> db0bd36f7b3dbdcb4f9cc4b6db85e1c550153ca1
 */
@Slf4j
@Component
public class CassandraCustomerSegmentAdapter implements CustomerSegmentAdapter {

<<<<<<< HEAD
    @Override
    public String getName() { return "cassandra"; }
=======
    // Note: inject CassandraOperations when wiring production
    // private final CassandraOperations cassandraOps;
>>>>>>> db0bd36f7b3dbdcb4f9cc4b6db85e1c550153ca1

    @Override
    public int estimateSegmentSize(Map<String, String> filters, SegmentSourceConfig config) {
        log.warn("[CASSANDRA] estimateSegmentSize not yet implemented.");
        throw new UnsupportedOperationException("Cassandra adapter is not yet implemented.");
    }

    @Override
<<<<<<< HEAD
    public List<CustomerRecord> fetchCustomers(Map<String, String> filters, SegmentSourceConfig config, int page, int pageSize) {
        log.warn("[CASSANDRA] fetchCustomers not yet implemented.");
        throw new UnsupportedOperationException("Cassandra adapter is not yet implemented.");
    }
=======
    public int estimateSegmentSize(Map<String, String> filters) {
        log.info("[CASSANDRA] estimateSegmentSize called with filters={}", filters);
        // Note: implement — example:
        // String cql = "SELECT segment_count FROM nbfc_customers.segment_estimates WHERE filter_key = ?";
        // return cassandraOps.queryForObject(cql, Integer.class, buildFilterKey(filters));
        throw new UnsupportedOperationException(
                "CassandraCustomerSegmentAdapter.estimateSegmentSize not implemented yet. " +
                "Set customer-segment.adapter=mock for local development.");
    }

    /**
     * {@inheritDoc}
     *
     * <p>Implementation note: use the DataStax driver's {@code PagingState} to
     * efficiently page through large result sets without offset-based pagination,
     * which degrades on Cassandra for large offsets.
     */
    @Override
    public List<CustomerRecord> fetchCustomers(Map<String, String> filters, int page, int pageSize) {
        log.info("[CASSANDRA] fetchCustomers page={} pageSize={} filters={}", page, pageSize, filters);
        // Note: implement — example:
        // SimpleStatement stmt = SimpleStatement.newInstance(
        //     buildCql(filters))
        //     .setPageSize(pageSize);
        // ResultSet rs = cassandraOps.getCqlOperations().queryForResultSet(stmt);
        // return StreamSupport.stream(rs.spliterator(), false)
        //     .map(this::mapRow)
        //     .collect(Collectors.toList());
        throw new UnsupportedOperationException(
                "CassandraCustomerSegmentAdapter.fetchCustomers not implemented yet. " +
                "Set customer-segment.adapter=mock for local development.");
    }

    // -----------------------------------------------------------------------
    // Helper — map a Cassandra Row to CustomerRecord
    // -----------------------------------------------------------------------

    // Note: uncomment and use when CassandraOperations is injected
    /*
    private CustomerRecord mapRow(Row row) {
        return CustomerRecord.builder()
                .customerId(row.getString("customer_id"))
                .mobile(row.getString("mobile"))
                .email(row.getString("email"))
                .activeLoanId(row.getString("active_loan_id"))
                .emiAmount(row.getBigDecimal("emi_amount"))
                .nextDueDate(row.getLocalDate("next_due_date"))
                .outstandingAmount(row.getBigDecimal("outstanding_amt"))
                .currentDpd(row.getInt("current_dpd"))
                .smsConsent(row.getBoolean("sms_consent"))
                .whatsappConsent(row.getBoolean("wa_consent"))
                .emailConsent(row.getBoolean("email_consent"))
                .pushConsent(row.getBoolean("push_consent"))
                .isDnd(row.getBoolean("is_dnd"))
                .deviceToken(row.getString("device_token"))
                .riskGrade(row.getString("risk_grade"))
                .branchCode(row.getString("branch_code"))
                .productType(row.getString("product_type"))
                .loanStatus(row.getString("loan_status"))
                .geography(row.getString("geography"))
                .build();
    }
    */
>>>>>>> db0bd36f7b3dbdcb4f9cc4b6db85e1c550153ca1
}
