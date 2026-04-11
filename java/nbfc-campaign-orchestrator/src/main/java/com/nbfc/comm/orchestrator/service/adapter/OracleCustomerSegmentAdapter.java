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
 * Production adapter that reads the eligible customer pool from an <strong>Oracle</strong>
 * source database (12c+).
 *
 * <h3>Activation</h3>
 * <pre>
 * customer-segment:
 *   adapter: oracle
 *   source:
 *     jdbc-url:          jdbc:oracle:thin:@//host:1521/ORCL
 *     username:          lms_user
 *     password:          lms_pass
 *     driver-class-name: oracle.jdbc.OracleDriver
 *     table-name:        LMS_OWNER.LOAN_ACCOUNTS
 * </pre>
 *
 * <h3>Pagination</h3>
 * Uses the Oracle 12c+ {@code OFFSET ? ROWS FETCH NEXT ? ROWS ONLY} syntax.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "customer-segment.adapter", havingValue = "oracle")
public class OracleCustomerSegmentAdapter implements CustomerSegmentAdapter {

    private final DataSourceAdapterProperties props;
    private JdbcTemplate jdbc;

    public OracleCustomerSegmentAdapter(DataSourceAdapterProperties props) {
        this.props = props;
    }

    @PostConstruct
    void init() {
        DataSourceAdapterProperties.Source src = props.getSource();
        DriverManagerDataSource ds = new DriverManagerDataSource();
        ds.setDriverClassName(StringUtils.hasText(src.getDriverClassName())
                ? src.getDriverClassName() : "oracle.jdbc.OracleDriver");
        ds.setUrl(src.getJdbcUrl());
        ds.setUsername(src.getUsername());
        ds.setPassword(src.getPassword());
        this.jdbc = new JdbcTemplate(ds);
        log.info("[ORACLE-ADAPTER] Initialised. table={} url={}", src.getTableName(), src.getJdbcUrl());
    }

    @Override
    public String getName() { return "oracle"; }

    @Override
    public int estimateSegmentSize(Map<String, String> filters) {
        WhereClause wc = buildWhere(filters);
        String sql = "SELECT COUNT(*) FROM " + props.getSource().getTableName() + wc.sql;
        log.debug("[ORACLE] estimateSegmentSize sql={}", sql);
        Integer count = jdbc.queryForObject(sql, Integer.class, wc.params.toArray());
        return count != null ? count : 0;
    }

    @Override
    public List<CustomerRecord> fetchCustomers(Map<String, String> filters, int page, int pageSize) {
        WhereClause wc = buildWhere(filters);
        List<Object> params = new ArrayList<>(wc.params);
        long offset = (long) page * pageSize;
        params.add(offset);
        params.add(pageSize);
        // Oracle 12c+ row-limiting syntax
        String sql = "SELECT * FROM " + props.getSource().getTableName()
                + wc.sql + " OFFSET ? ROWS FETCH NEXT ? ROWS ONLY";
        log.debug("[ORACLE] fetchCustomers page={} pageSize={}", page, pageSize);
        return jdbc.query(sql, new CustomerRowMapper(props.getSource()), params.toArray());
    }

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
                default -> { /* ignored */ }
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
            default -> log.warn("[ORACLE] Unknown dpd_bucket={}", bucket);
        }
    }

    private void appendLoanAmountFilter(StringBuilder sb, List<Object> params, String range,
                                         DataSourceAdapterProperties.Source src) {
        String[] parts = range.split("-");
        if (parts.length == 2) {
            try {
                sb.append(" AND ").append(src.col("outstandingAmount")).append(" BETWEEN ? AND ?");
                params.add(new BigDecimal(parts[0].trim()));
                params.add(new BigDecimal(parts[1].trim()));
            } catch (NumberFormatException e) {
                log.warn("[ORACLE] Invalid loan_amount range={}", range);
            }
        }
    }

    private record WhereClause(String sql, List<Object> params) {}

    private static class CustomerRowMapper implements RowMapper<CustomerRecord> {
        private final DataSourceAdapterProperties.Source src;
        CustomerRowMapper(DataSourceAdapterProperties.Source src) { this.src = src; }

        @Override
        public CustomerRecord mapRow(ResultSet rs, int rowNum) throws SQLException {
            return CustomerRecord.builder()
                    .customerId(safeStr(rs, src.col("customerId")))
                    .mobile(safeStr(rs, src.col("mobile")))
                    .email(safeStr(rs, src.col("email")))
                    .activeLoanId(safeStr(rs, src.col("activeLoanId")))
                    .emiAmount(safeDec(rs, src.col("emiAmount")))
                    .nextDueDate(safeDate(rs, src.col("nextDueDate")))
                    .outstandingAmount(safeDec(rs, src.col("outstandingAmount")))
                    .currentDpd(safeInt(rs, src.col("currentDpd")))
                    .smsConsent(safeBool(rs, src.col("smsConsent")))
                    .whatsappConsent(safeBool(rs, src.col("whatsappConsent")))
                    .emailConsent(safeBool(rs, src.col("emailConsent")))
                    .pushConsent(safeBool(rs, src.col("pushConsent")))
                    .ivrConsent(safeBool(rs, src.col("ivrConsent")))
                    .isDnd(safeBool(rs, src.col("isDnd")))
                    .riskGrade(safeStr(rs, src.col("riskGrade")))
                    .branchCode(safeStr(rs, src.col("branchCode")))
                    .productType(safeStr(rs, src.col("productType")))
                    .loanStatus(safeStr(rs, src.col("loanStatus")))
                    .geography(safeStr(rs, src.col("geography")))
                    .build();
        }
        private String safeStr(ResultSet rs, String c)  { try { return rs.getString(c); }    catch (Exception e) { return null; } }
        private BigDecimal safeDec(ResultSet rs, String c)  { try { return rs.getBigDecimal(c); } catch (Exception e) { return null; } }
        private Boolean safeBool(ResultSet rs, String c) { try { boolean v = rs.getBoolean(c); return rs.wasNull() ? null : v; } catch (Exception e) { return null; } }
        private Integer safeInt(ResultSet rs, String c)  { try { int v = rs.getInt(c); return rs.wasNull() ? null : v; } catch (Exception e) { return null; } }
        private LocalDate safeDate(ResultSet rs, String c) { try { java.sql.Date d = rs.getDate(c); return d != null ? d.toLocalDate() : null; } catch (Exception e) { return null; } }
    }
}
