package com.nbfc.comm.orchestrator.service;

import com.nbfc.comm.orchestrator.domain.CustomerRecord;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Responsible for fetching the set of customers that match a campaign's segment filters.
 *
 * <h3>Current implementation</h3>
 * Returns deterministic mock data so the orchestrator can be exercised locally without
 * a running Cassandra cluster.  The mock set contains 50 records covering a realistic
 * spread of product types, geographies, risk grades, DPD buckets, and consent flags.
 *
 * <h3>Production replacement</h3>
 * // TODO: Replace with Cassandra query using spring-data-cassandra
 * <ol>
 *   <li>Inject a {@code CassandraOperations} or a custom Cassandra repository.</li>
 *   <li>Map each {@link com.datastax.oss.driver.api.core.cql.Row} to {@link CustomerRecord}.</li>
 *   <li>Apply server-side filtering using Cassandra ALLOW FILTERING or a pre-built
 *       materialized view keyed on the most selective segment dimension.</li>
 *   <li>Use token-range pagination to stream the full result set in pages rather than
 *       pulling it all into memory.</li>
 * </ol>
 */
@Slf4j
@Service
public class SegmentQueryService {

    private static final int MOCK_TOTAL = 50;

    // Fixture arrays for realistic mock data generation
    private static final String[] PRODUCT_TYPES  = {"HOME_LOAN", "PERSONAL_LOAN", "AUTO_LOAN", "BUSINESS_LOAN", "GOLD_LOAN"};
    private static final String[] LOAN_STATUSES  = {"ACTIVE", "ACTIVE", "ACTIVE", "ACTIVE", "NPA"};  // weighted towards ACTIVE
    private static final String[] GEOGRAPHIES    = {"NORTH", "SOUTH", "EAST", "WEST"};
    private static final String[] RISK_GRADES    = {"A", "A", "B", "B", "C", "D"};  // weighted
    private static final String[] BRANCH_CODES   = {"BLR_001", "DEL_002", "MUM_003", "CHE_004", "HYD_005", "PUN_006", "KOL_007"};
    private static final String[] DPD_BUCKETS    = {"0", "0", "1-30", "1-30", "31-60", "61-90"};  // mostly current

    /**
     * Fetch a page of customers matching the given segment filters.
     *
     * <p>Pagination is zero-indexed: {@code page=0} is the first page.
     *
     * @param segmentFilters key-value filter criteria (may be empty — fetch all)
     * @param page           zero-based page index
     * @param pageSize       maximum number of records per page
     * @return list of matching {@link CustomerRecord} objects; empty list signals end of data
     */
    public List<CustomerRecord> fetchCustomers(Map<String, String> segmentFilters, int page, int pageSize) {
        log.debug("Fetching customers page={} pageSize={} filters={}", page, pageSize, segmentFilters);

        // TODO: Replace with Cassandra query using spring-data-cassandra

        List<CustomerRecord> allMock = buildMockCustomers();

        int fromIndex = page * pageSize;
        if (fromIndex >= allMock.size()) {
            return List.of();
        }
        int toIndex = Math.min(fromIndex + pageSize, allMock.size());
        List<CustomerRecord> page_ = new ArrayList<>(allMock.subList(fromIndex, toIndex));

        log.debug("Returning {} mock customer records for page {}", page_.size(), page);
        return page_;
    }

    /**
     * Estimate the total number of customers in the segment without fetching all rows.
     *
     * <p>In production this should execute a lightweight COUNT query or read a
     * pre-computed segment size metric from a cache / analytics store.
     *
     * @param segmentFilters key-value filter criteria
     * @return approximate count of customers in the segment
     */
    public int estimateSegmentSize(Map<String, String> segmentFilters) {
        // TODO: Replace with Cassandra query using spring-data-cassandra
        log.debug("Estimating segment size for filters={}", segmentFilters);
        return MOCK_TOTAL;
    }

    // -----------------------------------------------------------------------
    // Mock data builder
    // -----------------------------------------------------------------------

    private List<CustomerRecord> buildMockCustomers() {
        List<CustomerRecord> customers = new ArrayList<>(MOCK_TOTAL);

        for (int i = 0; i < MOCK_TOTAL; i++) {
            String customerId = String.format("CUST%06d", 100001 + i);
            String loanId     = String.format("LN%09d", 900000001L + i);

            // Distribute attributes deterministically across the fixture arrays
            String productType = PRODUCT_TYPES[i % PRODUCT_TYPES.length];
            String loanStatus  = LOAN_STATUSES[i % LOAN_STATUSES.length];
            String geography   = GEOGRAPHIES[i % GEOGRAPHIES.length];
            String riskGrade   = RISK_GRADES[i % RISK_GRADES.length];
            String branchCode  = BRANCH_CODES[i % BRANCH_CODES.length];

            // Vary DPD: first 35 customers are current/early-stage, rest are overdue
            int dpd = (i < 35) ? (i % 5) : (30 + (i % 60));

            // Consent: most customers have SMS + WhatsApp; every 7th is DND; email 70%
            boolean isDnd           = (i % 7 == 0);
            boolean smsConsent      = !isDnd;
            boolean whatsappConsent = !isDnd && (i % 3 != 0);
            boolean emailConsent    = !isDnd && (i % 10 < 7);
            boolean pushConsent     = !isDnd && (i % 5 != 0);

            BigDecimal emiAmount        = BigDecimal.valueOf(5000 + (i * 1500L));
            BigDecimal outstandingAmt   = BigDecimal.valueOf(100000 + (i * 25000L));
            LocalDate  nextDueDate      = LocalDate.now().plusDays(3 - (i % 10));

            customers.add(CustomerRecord.builder()
                    .customerId(customerId)
                    .mobile(String.format("+9198765%05d", 10000 + i))
                    .email(String.format("customer%d@example.com", 100001 + i))
                    .activeLoanId(loanId)
                    .emiAmount(emiAmount)
                    .nextDueDate(nextDueDate)
                    .outstandingAmount(outstandingAmt)
                    .currentDpd(dpd)
                    .smsConsent(smsConsent)
                    .whatsappConsent(whatsappConsent)
                    .emailConsent(emailConsent)
                    .pushConsent(pushConsent)
                    .isDnd(isDnd)
                    .deviceToken(pushConsent ? "FCM_TOKEN_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16) : null)
                    .riskGrade(riskGrade)
                    .branchCode(branchCode)
                    .productType(productType)
                    .loanStatus(loanStatus)
                    .geography(geography)
                    .build());
        }

        return customers;
    }
}
