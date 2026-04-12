import com.nbfc.comm.orchestrator.domain.SegmentSourceConfig;
import com.nbfc.comm.orchestrator.service.CustomerSegmentAdapter;
import com.nbfc.comm.orchestrator.service.SegmentConfigService;
import lombok.extern.slf4j.Slf4j;
import org.bson.Document;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Production adapter that reads the eligible customer pool from a <strong>MongoDB</strong>
 * collection.
 *
 * <h3>Activation</h3>
 * <pre>
 * customer-segment:
 *   adapter: mongodb
 *   source:
 *     mongo-uri:        mongodb://host:27017
 *     mongo-database:   lms
 *     mongo-collection: customers
 * </pre>
 *
 * <h3>Filter push-down</h3>
 * Uses Spring Data {@link Criteria} to build a server-side MongoDB query.
 * Pagination is via {@code skip()} / {@code limit()}.
 */
@Slf4j
@Component
public class MongoDbCustomerSegmentAdapter implements CustomerSegmentAdapter {

    private final SegmentConfigService configService;

    public MongoDbCustomerSegmentAdapter(SegmentConfigService configService) {
        this.configService = configService;
    }

    @Override
    public String getName() { return "mongodb"; }

    @Override
    public int estimateSegmentSize(Map<String, String> filters, SegmentSourceConfig config) {
        SegmentSourceConfig cfg = (config != null) ? config : configService.getActiveConfig();
        MongoTemplate mongoTemplate = configService.getMongoTemplate(cfg);

        Query query = buildQuery(filters, cfg);
        long count = mongoTemplate.count(query, Document.class, cfg.getMongoCollection());

        log.debug("[MONGODB] estimateSegmentSize count={} filters={}", count, filters);
        return (int) Math.min(count, Integer.MAX_VALUE);
    }

    @Override
    public List<CustomerRecord> fetchCustomers(Map<String, String> filters, SegmentSourceConfig config, int page, int pageSize) {
        SegmentSourceConfig cfg = (config != null) ? config : configService.getActiveConfig();
        MongoTemplate mongoTemplate = configService.getMongoTemplate(cfg);

        Query query = buildQuery(filters, cfg)
                .skip((long) page * pageSize)
                .limit(pageSize);

        log.debug("[MONGODB] fetchCustomers page={} pageSize={} filters={}", page, pageSize, filters);
        List<Document> docs = mongoTemplate.find(query, Document.class, cfg.getMongoCollection());

        List<CustomerRecord> result = new ArrayList<>(docs.size());
        for (Document doc : docs) {
            result.add(mapDoc(doc, cfg));
        }
        return result;
    }

    // ── Query builder ──────────────────────────────────────────────────────

    private Query buildQuery(Map<String, String> filters, SegmentSourceConfig config) {
        if (filters == null || filters.isEmpty()) return new Query();
        List<Criteria> criteriaList = new ArrayList<>();

        filters.forEach((key, value) -> {
            if (!StringUtils.hasText(value)) return;
            switch (key) {
                case "product_type" -> criteriaList.add(Criteria.where(col(config, "productType")).is(value));
                case "loan_status"  -> criteriaList.add(Criteria.where(col(config, "loanStatus")).is(value));
                case "geography"    -> criteriaList.add(Criteria.where(col(config, "geography")).is(value));
                case "branch"       -> criteriaList.add(Criteria.where(col(config, "branchCode")).is(value));
                case "risk_grade"   -> criteriaList.add(Criteria.where(col(config, "riskGrade")).is(value));
                case "dpd_bucket"   -> appendDpdCriteria(criteriaList, value, config);
                case "loan_amount"  -> appendLoanAmountCriteria(criteriaList, value, config);
                default -> log.debug("[MONGODB] Ignoring filter key={}", key);
            }
        });

        if (criteriaList.isEmpty()) return new Query();
        return new Query(new Criteria().andOperator(criteriaList.toArray(new Criteria[0])));
    }

    private String col(SegmentSourceConfig config, String logicalName) {
        return config.getColumnMappings().getOrDefault(logicalName, logicalName);
    }

    private void appendDpdCriteria(List<Criteria> list, String bucket,
                                    SegmentSourceConfig config) {
        String field = col(config, "currentDpd");
        switch (bucket) {
            case "0"     -> list.add(Criteria.where(field).is(0));
            case "1-30"  -> list.add(Criteria.where(field).gte(1).lte(30));
            case "31-60" -> list.add(Criteria.where(field).gte(31).lte(60));
            case "61-90" -> list.add(Criteria.where(field).gte(61).lte(90));
            case "90+"   -> list.add(Criteria.where(field).gt(90));
            default -> log.warn("[MONGODB] Unknown dpd_bucket={}", bucket);
        }
    }

    private void appendLoanAmountCriteria(List<Criteria> list, String range,
                                           SegmentSourceConfig config) {
        String[] parts = range.split("-");
        if (parts.length == 2) {
            try {
                list.add(Criteria.where(col(config, "outstandingAmount"))
                        .gte(new BigDecimal(parts[0].trim()))
                        .lte(new BigDecimal(parts[1].trim())));
            } catch (NumberFormatException e) {
                log.warn("[MONGODB] Invalid loan_amount range={}", range);
            }
        }
    }

    // ── Document → CustomerRecord mapper ──────────────────────────────────

    private CustomerRecord mapDoc(Document doc, SegmentSourceConfig config) {
        return CustomerRecord.builder()
                .customerId(docStr(doc, col(config, "customerId")))
                .mobile(docStr(doc, col(config, "mobile")))
                .email(docStr(doc, col(config, "email")))
                .activeLoanId(docStr(doc, col(config, "activeLoanId")))
                .emiAmount(docDec(doc, col(config, "emiAmount")))
                .nextDueDate(docDate(doc, col(config, "nextDueDate")))
                .outstandingAmount(docDec(doc, col(config, "outstandingAmount")))
                .currentDpd(docInt(doc, col(config, "currentDpd")))
                .smsConsent(docBool(doc, col(config, "smsConsent")))
                .whatsappConsent(docBool(doc, col(config, "whatsappConsent")))
                .emailConsent(docBool(doc, col(config, "emailConsent")))
                .pushConsent(docBool(doc, col(config, "pushConsent")))
                .ivrConsent(docBool(doc, col(config, "ivrConsent")))
                .isDnd(docBool(doc, col(config, "isDnd")))
                .riskGrade(docStr(doc, col(config, "riskGrade")))
                .branchCode(docStr(doc, col(config, "branchCode")))
                .productType(docStr(doc, col(config, "productType")))
                .loanStatus(docStr(doc, col(config, "loanStatus")))
                .geography(docStr(doc, col(config, "geography")))
                .build();
    }

    private String getString(Document doc, String key) {
        Object v = doc.get(key);
        return v != null ? v.toString() : null;
    }
    private String docStr(Document doc, String key)    { return getString(doc, key); }
    private BigDecimal docDec(Document doc, String key) {
        Object v = doc.get(key);
        if (v == null) return null;
        try { return new BigDecimal(v.toString()); } catch (Exception e) { return null; }
    }
    private Boolean docBool(Document doc, String key)  {
        Object v = doc.get(key);
        if (v instanceof Boolean b) return b;
        if (v instanceof Number n) return n.intValue() != 0;
        return null;
    }
    private Integer docInt(Document doc, String key)   {
        Object v = doc.get(key);
        if (v instanceof Number n) return n.intValue();
        return null;
    }
    private LocalDate docDate(Document doc, String key) {
        Object v = doc.get(key);
        if (v instanceof java.util.Date d) return d.toInstant()
                .atZone(java.time.ZoneId.systemDefault()).toLocalDate();
        if (v instanceof String s) { try { return LocalDate.parse(s); } catch (Exception e) { return null; } }
        return null;
    }
}
