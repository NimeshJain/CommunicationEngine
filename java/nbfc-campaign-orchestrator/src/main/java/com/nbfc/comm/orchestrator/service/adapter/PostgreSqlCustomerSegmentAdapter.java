package com.nbfc.comm.orchestrator.service.adapter;

import com.nbfc.comm.orchestrator.config.DataSourceAdapterProperties;
import com.nbfc.comm.orchestrator.domain.CustomerRecord;
import com.nbfc.comm.orchestrator.service.CustomerSegmentAdapter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import jakarta.annotation.PostConstruct;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.*;

/**
 * Production adapter that reads the eligible customer pool from a <strong>PostgreSQL</strong>
 * source database — completely separate from the orchestrator's own application database.
 *
 * <h3>Activation</h3>
 * <pre>
 * customer-segment:
 *   adapter: postgresql
 *   source:
 *     jdbc-url:           jdbc:postgresql://host:5432/lms_db
 *     username:           lms_user
 *     password:           lms_pass
 *     table-name:         loan_accounts
 *     column-mappings:    { customerId: cust_id, mobile: mobile_no, ... }
 * </pre>
 *
 * <h3>Filter push-down</h3>
 * All non-null values in the {@code filters} map are pushed into the SQL
 * {@code WHERE} clause as parameterised predicates, so only matching rows
 * cross the network.
 *
 * <h3>Pagination</h3>
 * Uses {@code LIMIT / OFFSET} — suitable for datasets up to ~5M rows.
 * For very large tables (20M+) consider switching to keyset pagination.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "customer-segment.adapter", havingValue = "postgresql")
public class PostgreSqlCustomerSegmentAdapter implements CustomerSegmentAdapter {

    private final DataSourceAdapterProperties props;
    private JdbcTemplate jdbc;

    public PostgreSqlCustomerSegmentAdapter(DataSourceAdapterProperties props) {
        this.props = props;
    }

    @PostConstruct
    void init() {
        DataSourceAdapterProperties.Source src = props.getSource();
        DriverManagerDataSource ds = new DriverManagerDataSource();
        ds.setDriverClassName(
                StringUtils.hasText(src.getDriverClassName())
                        ? src.getDriverClassName() : "org.postgresql.Driver");
        ds.setUrl(src.getJdbcUrl());
        ds.setUsername(src.getUsername());
        ds.setPassword(src.getPassword());
        this.jdbc = new JdbcTemplate(ds);
        log.info("[POSTGRESQL-ADAPTER] Initialised. table={} url={}",
                src.getTableName(), src.getJdbcUrl());
    }

    @Override
    public String getName() { return "postgresql"; }

    @Override
    public int estimateSegmentSize(Map<String, String> filters) {
        WhereClause wc = buildWhere(filters);
        String sql = "SELECT COUNT(*) FROM " + props.getSource().getTableName() + wc.sql;
        log.debug("[POSTGRESQL] estimateSegmentSize sql={} params={}", sql, wc.params);
        Integer count = jdbc.queryForObject(sql, Integer.class, wc.params.toArray());
        return count != null ? count : 0;
    }

    @Override
    public List<CustomerRecord> fetchCustomers(Map<String, String> filters, int page, int pageSize) {
        WhereClause wc = buildWhere(filters);
        List<Object> params = new ArrayList<>(wc.params);
        params.add(pageSize);
        params.add((long) page * pageSize);
        String sql = "SELECT * FROM " + props.getSource().getTableName()
                + wc.sql + " LIMIT ? OFFSET ?";
        log.debug("[POSTGRESQL] fetchCustomers page={} pageSize={} sql={}", page, pageSize, sql);
        return jdbc.query(sql, new CustomerRowMapper(props.getSource()), params.toArray());
    }

    // ── Where clause builder ───────────────────────────────────────────────

    private WhereClause buildWhere(Map<String, String> filters) {
        if (filters == null || filters.isEmpty()) return new WhereClause("", List.of());

        DataSourceAdapterProperties.Source src = props.getSource();
        StringBuilder sb = new StringBuilder(" WHERE 1=1");
        List<Object> params = new ArrayList<>();

        filters.forEach((key, value) -> {
            if (!StringUtils.hasText(value)) return;
            switch (key) {
                case "product_type" -> { sb.append(" AND ").append(src.col("productType")).append(" = ?"); params.add(value); }
                case "loan_status"  -> { sb.append(" AND ").append(src.col("loanStatus")).append(" = ?"); params.add(value); }
                case "geography"    -> { sb.append(" AND ").append(src.col("geography")).append(" = ?"); params.add(value); }
                case "branch"       -> { sb.append(" AND ").append(src.col("branchCode")).append(" = ?"); params.add(value); }
                case "risk_grade"   -> { sb.append(" AND ").append(src.col("riskGrade")).append(" = ?"); params.add(value); }
                case "dpd_bucket"   -> appendDpdFilter(sb, params, value, src);
                case "loan_amount"  -> appendLoanAmountFilter(sb, params, value, src);
                default -> log.debug("[POSTGRESQL] Ignoring unknown filter key={}", key);
            }
        });
        return new WhereClause(sb.toString(), params);
    }

    private void appendDpdFilter(StringBuilder sb, List<Object> params, String bucket,
                                  DataSourceAdapterProperties.Source src) {
        String col = src.col("currentDpd");
        switch (bucket) {
            case "0"    -> { sb.append(" AND ").append(col).append(" = ?"); params.add(0); }
            case "1-30" -> { sb.append(" AND ").append(col).append(" BETWEEN ? AND ?"); params.add(1); params.add(30); }
            case "31-60"-> { sb.append(" AND ").append(col).append(" BETWEEN ? AND ?"); params.add(31); params.add(60); }
            case "61-90"-> { sb.append(" AND ").append(col).append(" BETWEEN ? AND ?"); params.add(61); params.add(90); }
            case "90+"  -> { sb.append(" AND ").append(col).append(" > ?"); params.add(90); }
            default -> log.warn("[POSTGRESQL] Unknown dpd_bucket value={}", bucket);
        }
    }

    private void appendLoanAmountFilter(StringBuilder sb, List<Object> params, String range,
                                         DataSourceAdapterProperties.Source src) {
        String col = src.col("outstandingAmount");
        String[] parts = range.split("-");
        if (parts.length == 2) {
            try {
                sb.append(" AND ").append(col).append(" BETWEEN ? AND ?");
                params.add(new BigDecimal(parts[0].trim()));
                params.add(new BigDecimal(parts[1].trim()));
            } catch (NumberFormatException e) {
                log.warn("[POSTGRESQL] Invalid loan_amount range={}", range);
            }
        }
    }

    private record WhereClause(String sql, List<Object> params) {}

    // ── Row mapper ─────────────────────────────────────────────────────────

    private static class CustomerRowMapper implements RowMapper<CustomerRecord> {
        private final DataSourceAdapterProperties.Source src;
        CustomerRowMapper(DataSourceAdapterProperties.Source src) { this.src = src; }

        @Override
        public CustomerRecord mapRow(ResultSet rs, int rowNum) throws SQLException {
            return CustomerRecord.builder()
                    .customerId(getString(rs, src.col("customerId")))
                    .mobile(getString(rs, src.col("mobile")))
                    .email(getString(rs, src.col("email")))
                    .activeLoanId(getString(rs, src.col("activeLoanId")))
                    .emiAmount(getBigDecimal(rs, src.col("emiAmount")))
                    .nextDueDate(getLocalDate(rs, src.col("nextDueDate")))
                    .outstandingAmount(getBigDecimal(rs, src.col("outstandingAmount")))
                    .currentDpd(getInt(rs, src.col("currentDpd")))
                    .smsConsent(getBoolean(rs, src.col("smsConsent")))
                    .whatsappConsent(getBoolean(rs, src.col("whatsappConsent")))
                    .emailConsent(getBoolean(rs, src.col("emailConsent")))
                    .pushConsent(getBoolean(rs, src.col("pushConsent")))
                    .ivrConsent(getBoolean(rs, src.col("ivrConsent")))
                    .isDnd(getBoolean(rs, src.col("isDnd")))
                    .riskGrade(getString(rs, src.col("riskGrade")))
                    .branchCode(getString(rs, src.col("branchCode")))
                    .productType(getString(rs, src.col("productType")))
                    .loanStatus(getString(rs, src.col("loanStatus")))
                    .geography(getString(rs, src.col("geography")))
                    .build();
        }

        private String getString(ResultSet rs, String col) {
            try { return rs.getString(col); } catch (Exception e) { return null; }
        }
        private BigDecimal getBigDecimal(ResultSet rs, String col) {
            try { return rs.getBigDecimal(col); } catch (Exception e) { return null; }
        }
        private Boolean getBoolean(ResultSet rs, String col) {
            try { boolean v = rs.getBoolean(col); return rs.wasNull() ? null : v; } catch (Exception e) { return null; }
        }
        private Integer getInt(ResultSet rs, String col) {
            try { int v = rs.getInt(col); return rs.wasNull() ? null : v; } catch (Exception e) { return null; }
        }
        private LocalDate getLocalDate(ResultSet rs, String col) {
            try {
                java.sql.Date d = rs.getDate(col);
                return d != null ? d.toLocalDate() : null;
            } catch (Exception e) { return null; }
        }
    }
}
