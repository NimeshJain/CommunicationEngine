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
public class OracleCustomerSegmentAdapter implements CustomerSegmentAdapter {

    private final SegmentConfigService configService;

    public OracleCustomerSegmentAdapter(SegmentConfigService configService) {
        this.configService = configService;
    }

    @Override
    public String getName() { return "oracle"; }

    @Override
    public int estimateSegmentSize(Map<String, String> filters, SegmentSourceConfig config) {
        SegmentSourceConfig cfg = (config != null) ? config : configService.getActiveConfig();
        JdbcTemplate jdbc = configService.getJdbcTemplate(cfg);

        WhereClause wc = buildWhere(filters, cfg);
        String sql = "SELECT COUNT(*) FROM " + cfg.getSourceExpression() + wc.sql;

        log.debug("[ORACLE] estimateSegmentSize sql={}", sql);
        Integer count = jdbc.queryForObject(sql, Integer.class, wc.params.toArray());
        return count != null ? count : 0;
    }

    @Override
    public List<CustomerRecord> fetchCustomers(Map<String, String> filters, SegmentSourceConfig config, int page, int pageSize) {
        SegmentSourceConfig cfg = (config != null) ? config : configService.getActiveConfig();
        JdbcTemplate jdbc = configService.getJdbcTemplate(cfg);

        WhereClause wc = buildWhere(filters, cfg);
        List<Object> params = new ArrayList<>(wc.params);
        long offset = (long) page * pageSize;
        params.add(offset);
        params.add(pageSize);

        // Oracle 12c+ row-limiting syntax
        String sql = "SELECT * FROM " + cfg.getSourceExpression()
                + wc.sql + " OFFSET ? ROWS FETCH NEXT ? ROWS ONLY";

        log.debug("[ORACLE] fetchCustomers page={} pageSize={} sql={}", page, pageSize, sql);
        return jdbc.query(sql, new CustomerRowMapper(cfg), params.toArray());
    }

    private WhereClause buildWhere(Map<String, String> filters, SegmentSourceConfig config) {
        if (filters == null || filters.isEmpty()) return new WhereClause("", List.of());

        StringBuilder sb = new StringBuilder(" WHERE 1=1");
        List<Object> params = new ArrayList<>();

        filters.forEach((key, value) -> {
            if (!StringUtils.hasText(value)) return;

            // 1. Handle "Special" legacy filters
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

    private String col(SegmentSourceConfig config, String logicalName) {
        return config.getColumnMappings().getOrDefault(logicalName, logicalName);
    }

    private String toCamelCase(String s) {
        if (!s.contains("_")) return s;
        StringBuilder sb = new StringBuilder();
        boolean nextUpper = false;
        for (char c : s.toCharArray()) {
            if (c == '_') nextUpper = true;
            else {
                sb.append(nextUpper ? Character.toUpperCase(c) : c);
                nextUpper = false;
            }
        }
        return sb.toString();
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
            default -> log.warn("[ORACLE] Unknown dpd_bucket={}", bucket);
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
                log.warn("[ORACLE] Invalid loan_amount range={}", range);
            }
        }
    }

    private record WhereClause(String sql, List<Object> params) {}

    private static class CustomerRowMapper implements RowMapper<CustomerRecord> {
        private final SegmentSourceConfig config;
        CustomerRowMapper(SegmentSourceConfig config) { this.config = config; }

        @Override
        public CustomerRecord mapRow(ResultSet rs, int rowNum) throws SQLException {
            return CustomerRecord.builder()
                    .customerId(safeStr(rs, col("customerId")))
                    .mobile(safeStr(rs, col("mobile")))
                    .email(safeStr(rs, col("email")))
                    .activeLoanId(safeStr(rs, col("activeLoanId")))
                    .emiAmount(safeDec(rs, col("emiAmount")))
                    .nextDueDate(safeDate(rs, col("nextDueDate")))
                    .outstandingAmount(safeDec(rs, col("outstandingAmount")))
                    .currentDpd(safeInt(rs, col("currentDpd")))
                    .smsConsent(safeBool(rs, col("smsConsent")))
                    .whatsappConsent(safeBool(rs, col("whatsappConsent")))
                    .emailConsent(safeBool(rs, col("emailConsent")))
                    .pushConsent(safeBool(rs, col("pushConsent")))
                    .ivrConsent(safeBool(rs, col("ivrConsent")))
                    .isDnd(safeBool(rs, col("isDnd")))
                    .riskGrade(safeStr(rs, col("riskGrade")))
                    .branchCode(safeStr(rs, col("branchCode")))
                    .productType(safeStr(rs, col("productType")))
                    .loanStatus(safeStr(rs, col("loanStatus")))
                    .geography(safeStr(rs, col("geography")))
                    .build();
        }

        private String col(String logicalName) {
            return config.getColumnMappings().getOrDefault(logicalName, logicalName);
        }
        private String safeStr(ResultSet rs, String c)  { try { return rs.getString(c); }    catch (Exception e) { return null; } }
        private BigDecimal safeDec(ResultSet rs, String c)  { try { return rs.getBigDecimal(c); } catch (Exception e) { return null; } }
        private Boolean safeBool(ResultSet rs, String c) { try { boolean v = rs.getBoolean(c); return rs.wasNull() ? null : v; } catch (Exception e) { return null; } }
        private Integer safeInt(ResultSet rs, String c)  { try { int v = rs.getInt(c); return rs.wasNull() ? null : v; } catch (Exception e) { return null; } }
        private LocalDate safeDate(ResultSet rs, String c) { try { java.sql.Date d = rs.getDate(c); return d != null ? d.toLocalDate() : null; } catch (Exception e) { return null; } }
    }
}
