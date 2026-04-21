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
 */
@Slf4j
@Component
public class CassandraCustomerSegmentAdapter implements CustomerSegmentAdapter {

    @Override
    public String getName() { return "cassandra"; }

    // Note: inject CassandraOperations when wiring production
    // private final CassandraOperations cassandraOps;

    @Override
    public int estimateSegmentSize(Map<String, String> filters, SegmentSourceConfig config) {
        log.warn("[CASSANDRA] estimateSegmentSize not yet implemented.");
        throw new UnsupportedOperationException(
                "CassandraCustomerSegmentAdapter.estimateSegmentSize not implemented yet. " +
                "Set customer-segment.adapter=mock for local development.");
    }

    @Override
    public List<CustomerRecord> fetchCustomers(Map<String, String> filters, SegmentSourceConfig config, int page, int pageSize) {
        log.info("[CASSANDRA] fetchCustomers page={} pageSize={} filters={}", page, pageSize, filters);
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
}
