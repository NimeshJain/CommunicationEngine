package com.nbfc.comm.orchestrator.service.adapter;

import com.nbfc.comm.orchestrator.domain.CustomerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for MockCustomerSegmentAdapter filter logic.
 * Verifies that in-memory filter matching works correctly for all supported
 * filter keys — this doubles as behaviour documentation for DB adapters.
 */
class MockAdapterFilterTest {

    private MockCustomerSegmentAdapter adapter;

    @BeforeEach
    void setUp() {
        adapter = new MockCustomerSegmentAdapter();
    }

    @Test
    @DisplayName("No filters returns all 50 mock records")
    void noFilters_returnsAll() {
        int size = adapter.estimateSegmentSize(Map.of());
        assertThat(size).isEqualTo(50);
    }

    @Test
    @DisplayName("product_type filter narrows the result set")
    void productTypeFilter_narrowsResults() {
        int all = adapter.estimateSegmentSize(Map.of());
        int filtered = adapter.estimateSegmentSize(Map.of("product_type", "HOME_LOAN"));
        assertThat(filtered).isGreaterThan(0).isLessThan(all);
    }

    @Test
    @DisplayName("loan_status=NPA returns only NPA customers")
    void loanStatusNpa_returnsNpaOnly() {
        List<CustomerRecord> npa = adapter.fetchCustomers(
                Map.of("loan_status", "NPA"), 0, 100);
        assertThat(npa).isNotEmpty();
        assertThat(npa).allMatch(c -> "NPA".equals(c.getLoanStatus()));
    }

    @Test
    @DisplayName("dpd_bucket=0 returns only zero-DPD customers")
    void dpdBucket0_returnsZeroDpd() {
        List<CustomerRecord> results = adapter.fetchCustomers(
                Map.of("dpd_bucket", "0"), 0, 100);
        assertThat(results).isNotEmpty();
        assertThat(results).allMatch(c -> c.getCurrentDpd() != null && c.getCurrentDpd() == 0);
    }

    @Test
    @DisplayName("dpd_bucket=1-30 returns customers with DPD between 1 and 30")
    void dpdBucket_1to30() {
        List<CustomerRecord> results = adapter.fetchCustomers(
                Map.of("dpd_bucket", "1-30"), 0, 100);
        assertThat(results).isNotEmpty();
        assertThat(results).allMatch(c ->
                c.getCurrentDpd() != null && c.getCurrentDpd() >= 1 && c.getCurrentDpd() <= 30);
    }

    @Test
    @DisplayName("geography filter narrows results")
    void geographyFilter() {
        List<CustomerRecord> results = adapter.fetchCustomers(
                Map.of("geography", "NORTH"), 0, 100);
        assertThat(results).isNotEmpty();
        assertThat(results).allMatch(c -> "NORTH".equals(c.getGeography()));
    }

    @Test
    @DisplayName("risk_grade filter narrows results")
    void riskGradeFilter() {
        List<CustomerRecord> results = adapter.fetchCustomers(
                Map.of("risk_grade", "A"), 0, 100);
        assertThat(results).isNotEmpty();
        assertThat(results).allMatch(c -> "A".equals(c.getRiskGrade()));
    }

    @Test
    @DisplayName("Combined filters narrow the pool further than single filters")
    void combinedFilters_narrowsFurther() {
        int single = adapter.estimateSegmentSize(Map.of("geography", "SOUTH"));
        int combined = adapter.estimateSegmentSize(
                Map.of("geography", "SOUTH", "loan_status", "ACTIVE"));
        assertThat(combined).isLessThanOrEqualTo(single);
    }

    @Test
    @DisplayName("Impossible filter combination returns zero results")
    void impossibleFilter_returnsZero() {
        // NPA customers should not have 0 DPD
        int count = adapter.estimateSegmentSize(
                Map.of("loan_status", "NPA", "dpd_bucket", "0"));
        assertThat(count).isZero();
    }

    @Test
    @DisplayName("Pagination works correctly on filtered result set")
    void pagination_onFilteredSet() {
        List<CustomerRecord> page0 = adapter.fetchCustomers(
                Map.of("loan_status", "ACTIVE"), 0, 5);
        List<CustomerRecord> page1 = adapter.fetchCustomers(
                Map.of("loan_status", "ACTIVE"), 1, 5);
        assertThat(page0).hasSize(5);
        // Pages must not overlap
        assertThat(page0.stream().map(CustomerRecord::getCustomerId).toList())
                .doesNotContainAnyElementsOf(
                        page1.stream().map(CustomerRecord::getCustomerId).toList());
    }

    @Test
    @DisplayName("Past-end page returns empty list")
    void pasteEndPage_returnsEmpty() {
        List<CustomerRecord> result = adapter.fetchCustomers(Map.of(), 1000, 100);
        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("All records have ivrConsent field set (not null)")
    void ivrConsent_isPresent() {
        List<CustomerRecord> all = adapter.fetchCustomers(Map.of(), 0, 100);
        assertThat(all).allMatch(c -> c.getIvrConsent() != null);
    }
}
