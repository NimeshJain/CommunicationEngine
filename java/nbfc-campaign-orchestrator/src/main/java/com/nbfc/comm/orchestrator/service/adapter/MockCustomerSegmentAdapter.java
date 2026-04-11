package com.nbfc.comm.orchestrator.service.adapter;

import com.nbfc.comm.orchestrator.domain.CustomerRecord;
import com.nbfc.comm.orchestrator.service.CustomerSegmentAdapter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * In-memory deterministic mock adapter — active by default for local development.
 *
 * <p>Generates 50 realistic {@link CustomerRecord} objects covering a spread of
 * product types, geographies, risk grades, DPD buckets, and consent flags.
 * No external service or database is required.
 *
 * <p>Activate via {@code application.yml}:
 * <pre>
 * customer-segment:
 *   adapter: mock
 * </pre>
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "customer-segment.adapter", havingValue = "mock", matchIfMissing = true)
public class MockCustomerSegmentAdapter implements CustomerSegmentAdapter {

    private static final int MOCK_TOTAL = 50;

    private static final String[] PRODUCT_TYPES = {"HOME_LOAN", "PERSONAL_LOAN", "AUTO_LOAN", "BUSINESS_LOAN", "GOLD_LOAN"};
    private static final String[] LOAN_STATUSES = {"ACTIVE", "ACTIVE", "ACTIVE", "ACTIVE", "NPA"};
    private static final String[] GEOGRAPHIES   = {"NORTH", "SOUTH", "EAST", "WEST"};
    private static final String[] RISK_GRADES   = {"A", "A", "B", "B", "C", "D"};
    private static final String[] BRANCH_CODES  = {"BLR_001", "DEL_002", "MUM_003", "CHE_004", "HYD_005", "PUN_006", "KOL_007"};

    @Override
    public String getName() {
        return "mock";
    }

    @Override
    public int estimateSegmentSize(Map<String, String> filters) {
        log.debug("[MOCK] Estimating segment size for filters={}", filters);
        return (int) buildMockCustomers().stream().filter(c -> matchesFilters(c, filters)).count();
    }

    @Override
    public List<CustomerRecord> fetchCustomers(Map<String, String> filters, int page, int pageSize) {
        log.debug("[MOCK] Fetching customers page={} pageSize={} filters={}", page, pageSize, filters);

        List<CustomerRecord> all = buildMockCustomers().stream()
                .filter(c -> matchesFilters(c, filters))
                .collect(Collectors.toList());

        int fromIndex = page * pageSize;
        if (fromIndex >= all.size()) return List.of();
        int toIndex = Math.min(fromIndex + pageSize, all.size());
        return new ArrayList<>(all.subList(fromIndex, toIndex));
    }

    // -----------------------------------------------------------------------
    // In-memory filter matching
    // -----------------------------------------------------------------------

    private boolean matchesFilters(CustomerRecord c, Map<String, String> filters) {
        if (filters == null || filters.isEmpty()) return true;
        for (Map.Entry<String, String> entry : filters.entrySet()) {
            String key = entry.getKey();
            String value = entry.getValue();
            if (!StringUtils.hasText(value)) continue;
            boolean match = switch (key) {
                case "product_type" -> value.equalsIgnoreCase(c.getProductType());
                case "loan_status"  -> value.equalsIgnoreCase(c.getLoanStatus());
                case "geography"    -> value.equalsIgnoreCase(c.getGeography());
                case "branch"       -> value.equalsIgnoreCase(c.getBranchCode());
                case "risk_grade"   -> value.equalsIgnoreCase(c.getRiskGrade());
                case "dpd_bucket"   -> matchesDpd(c.getCurrentDpd(), value);
                case "loan_amount"  -> matchesLoanAmount(c.getOutstandingAmount(), value);
                default -> true; // unknown filters are ignored
            };
            if (!match) return false;
        }
        return true;
    }

    private boolean matchesDpd(Integer dpd, String bucket) {
        if (dpd == null) return false;
        return switch (bucket) {
            case "0"     -> dpd == 0;
            case "1-30"  -> dpd >= 1  && dpd <= 30;
            case "31-60" -> dpd >= 31 && dpd <= 60;
            case "61-90" -> dpd >= 61 && dpd <= 90;
            case "90+"   -> dpd > 90;
            default -> true;
        };
    }

    private boolean matchesLoanAmount(BigDecimal amount, String range) {
        if (amount == null) return false;
        String[] parts = range.split("-");
        if (parts.length != 2) return true;
        try {
            BigDecimal min = new BigDecimal(parts[0].trim());
            BigDecimal max = new BigDecimal(parts[1].trim());
            return amount.compareTo(min) >= 0 && amount.compareTo(max) <= 0;
        } catch (NumberFormatException e) {
            return true;
        }
    }

    private List<CustomerRecord> buildMockCustomers() {
        List<CustomerRecord> customers = new ArrayList<>(MOCK_TOTAL);

        for (int i = 0; i < MOCK_TOTAL; i++) {
            String customerId = String.format("CUST%06d", 100001 + i);
            String loanId     = String.format("LN%09d", 900000001L + i);

            String productType = PRODUCT_TYPES[i % PRODUCT_TYPES.length];
            String loanStatus  = LOAN_STATUSES[i % LOAN_STATUSES.length];
            String geography   = GEOGRAPHIES[i % GEOGRAPHIES.length];
            String riskGrade   = RISK_GRADES[i % RISK_GRADES.length];
            String branchCode  = BRANCH_CODES[i % BRANCH_CODES.length];

            int dpd = (i < 35) ? (i % 5) : (30 + (i % 60));

            boolean isDnd           = (i % 7 == 0);
            boolean smsConsent      = !isDnd;
            boolean whatsappConsent = !isDnd && (i % 3 != 0);
            boolean emailConsent    = !isDnd && (i % 10 < 7);
            boolean pushConsent     = !isDnd && (i % 5 != 0);
            boolean ivrConsent      = !isDnd && (i % 4 != 0);

            BigDecimal emiAmount      = BigDecimal.valueOf(5000 + (i * 1500L));
            BigDecimal outstandingAmt = BigDecimal.valueOf(100000 + (i * 25000L));
            LocalDate  nextDueDate    = LocalDate.now().plusDays(3 - (i % 10));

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
                    .ivrConsent(ivrConsent)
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
