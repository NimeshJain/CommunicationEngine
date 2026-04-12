import com.nbfc.comm.orchestrator.domain.SegmentSourceConfig;
import com.nbfc.comm.orchestrator.service.CustomerSegmentAdapter;
import com.nbfc.comm.orchestrator.service.SegmentConfigService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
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
public class PostgreSqlCustomerSegmentAdapter implements CustomerSegmentAdapter {

    private final SegmentConfigService configService;

    public PostgreSqlCustomerSegmentAdapter(SegmentConfigService configService) {
        this.configService = configService;
    }

    @Override
    public String getName() { return "postgresql"; }

    @Override
    public int estimateSegmentSize(Map<String, String> filters, SegmentSourceConfig config) {
        SegmentSourceConfig cfg = (config != null) ? config : configService.getActiveConfig();
        JdbcTemplate jdbc = configService.getJdbcTemplate(cfg);

        WhereClause wc = buildWhere(filters, cfg);
        String sql = "SELECT COUNT(*) FROM " + cfg.getSourceExpression() + wc.sql;

        log.debug("[POSTGRESQL] estimateSegmentSize sql={} params={}", sql, wc.params);
        Integer count = jdbc.queryForObject(sql, Integer.class, wc.params.toArray());
        return count != null ? count : 0;
    }

    @Override
    public List<CustomerRecord> fetchCustomers(Map<String, String> filters, SegmentSourceConfig config, int page, int pageSize) {
        SegmentSourceConfig cfg = (config != null) ? config : configService.getActiveConfig();
        JdbcTemplate jdbc = configService.getJdbcTemplate(cfg);

        WhereClause wc = buildWhere(filters, cfg);
        List<Object> params = new ArrayList<>(wc.params);
        params.add(pageSize);
        params.add((long) page * pageSize);

        String sql = "SELECT * FROM " + cfg.getSourceExpression()
                + wc.sql + " LIMIT ? OFFSET ?";

        log.debug("[POSTGRESQL] fetchCustomers page={} pageSize={} sql={}", page, pageSize, sql);
        return jdbc.query(sql, new CustomerRowMapper(cfg), params.toArray());
    }

    // ── Where clause builder ───────────────────────────────────────────────

    private WhereClause buildWhere(Map<String, String> filters, SegmentSourceConfig config) {
        if (filters == null || filters.isEmpty()) return new WhereClause("", List.of());

        StringBuilder sb = new StringBuilder(" WHERE 1=1");
        List<Object> params = new ArrayList<>();

        filters.forEach((key, value) -> {
            if (!StringUtils.hasText(value)) return;

            // 1. Handle "Special" legacy filters first (DPD buckets, Loan ranges)
            if ("dpd_bucket".equalsIgnoreCase(key)) {
                appendDpdFilter(sb, params, value, config);
                return;
            }
            if ("loan_amount".equalsIgnoreCase(key)) {
                appendLoanAmountFilter(sb, params, value, config);
                return;
            }

            // 2. Resolve logical key to physical column
            String logicalName = toCamelCase(key);
            String physicalCol = col(config, logicalName);

            // 3. Dynamic clause generation
            if (value.contains("-") && !value.startsWith("-")) {
                String[] parts = value.split("-");
                if (parts.length == 2) {
                    sb.append(" AND ").append(physicalCol).append(" BETWEEN ? AND ?");
                    params.add(parts[0].trim());
                    params.add(parts[1].trim());
                }
            } else if (value.contains(",") || value.contains("|")) {
                String[] items = value.split("[,|]");
                sb.append(" AND ").append(physicalCol).append(" IN (")
                  .append(String.join(",", Collections.nCopies(items.length, "?")))
                  .append(")");
                for (String item : items) params.add(item.trim());
            } else {
                sb.append(" AND ").append(physicalCol).append(" = ?");
                params.add(value);
            }
        });
        return new WhereClause(sb.toString(), params);
    }

    private void appendDpdFilter(StringBuilder sb, List<Object> params, String bucket,
                                  SegmentSourceConfig config) {
        String col = col(config, "currentDpd");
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
                                         SegmentSourceConfig config) {
        String col = col(config, "outstandingAmount");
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

    private String col(SegmentSourceConfig config, String logicalName) {
        return config.getColumnMappings().getOrDefault(logicalName, logicalName);
    }

    private record WhereClause(String sql, List<Object> params) {}

    private String toCamelCase(String s) {
        if (!s.contains("_")) return s;
        StringBuilder sb = new StringBuilder();
        boolean nextUpper = false;
        for (char c : s.toCharArray()) {
            if (c == '_') {
                nextUpper = true;
            } else {
                sb.append(nextUpper ? Character.toUpperCase(c) : c);
                nextUpper = false;
            }
        }
        return sb.toString();
    }

    // ── Row mapper ─────────────────────────────────────────────────────────

    private static class CustomerRowMapper implements RowMapper<CustomerRecord> {
        private final SegmentSourceConfig config;
        CustomerRowMapper(SegmentSourceConfig config) { this.config = config; }

        @Override
        public CustomerRecord mapRow(ResultSet rs, int rowNum) throws SQLException {
            return CustomerRecord.builder()
                    .customerId(getString(rs, col("customerId")))
                    .mobile(getString(rs, col("mobile")))
                    .email(getString(rs, col("email")))
                    .activeLoanId(getString(rs, col("activeLoanId")))
                    .emiAmount(getBigDecimal(rs, col("emiAmount")))
                    .nextDueDate(getLocalDate(rs, col("nextDueDate")))
                    .outstandingAmount(getBigDecimal(rs, col("outstandingAmount")))
                    .currentDpd(getInt(rs, col("currentDpd")))
                    .smsConsent(getBoolean(rs, col("smsConsent")))
                    .whatsappConsent(getBoolean(rs, col("whatsappConsent")))
                    .emailConsent(getBoolean(rs, col("emailConsent")))
                    .pushConsent(getBoolean(rs, col("pushConsent")))
                    .ivrConsent(getBoolean(rs, col("ivrConsent")))
                    .isDnd(getBoolean(rs, col("isDnd")))
                    .riskGrade(getString(rs, col("riskGrade")))
                    .branchCode(getString(rs, col("branchCode")))
                    .productType(getString(rs, col("productType")))
                    .loanStatus(getString(rs, col("loanStatus")))
                    .geography(getString(rs, col("geography")))
                    .build();
        }

        private String col(String logicalName) {
            return config.getColumnMappings().getOrDefault(logicalName, logicalName);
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
