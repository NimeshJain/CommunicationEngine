package com.nbfc.comm.orchestrator.service.adapter;

import com.nbfc.comm.orchestrator.domain.CustomerRecord;
import com.nbfc.comm.orchestrator.domain.SegmentSourceConfig;
import com.nbfc.comm.orchestrator.service.CustomerSegmentAdapter;
import com.nbfc.comm.orchestrator.service.SegmentConfigService;
import lombok.RequiredArgsConstructor;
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
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MongoDbCustomerSegmentAdapter implements CustomerSegmentAdapter {

    private final SegmentConfigService configService;

    @Override
    public String getName() { return "mongodb"; }

    @Override
    public int estimateSegmentSize(Map<String, String> filters, SegmentSourceConfig config) {
        SegmentSourceConfig cfg = (config != null) ? config : configService.getActiveConfig();
        MongoTemplate mongoTemplate = configService.getMongoTemplate(cfg);

        Query query = buildQuery(filters, cfg);
        long count = mongoTemplate.count(query, Document.class, cfg.getSourceExpression());
        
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
        List<Document> docs = mongoTemplate.find(query, Document.class, cfg.getSourceExpression());
        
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
            String physicalCol = col(config, key.contains("_") ? toCamelCase(key) : key);

            if ("dpd_bucket".equalsIgnoreCase(key)) {
                appendDpdCriteria(criteriaList, value, config);
            } else if ("loan_amount".equalsIgnoreCase(key)) {
                appendLoanAmountCriteria(criteriaList, value, config);
            } else {
                criteriaList.add(Criteria.where(physicalCol).is(value));
            }
        });

        if (criteriaList.isEmpty()) return new Query();
        return new Query(new Criteria().andOperator(criteriaList.toArray(new Criteria[0])));
    }

    private void appendDpdCriteria(List<Criteria> list, String bucket, SegmentSourceConfig config) {
        String field = col(config, "currentDpd");
        switch (bucket) {
            case "0"     -> list.add(Criteria.where(field).is(0));
            case "1-30"  -> list.add(Criteria.where(field).gte(1).lte(30));
            case "31-60" -> list.add(Criteria.where(field).gte(31).lte(60));
            case "61-90" -> list.add(Criteria.where(field).gte(61).lte(90));
            case "90+"   -> list.add(Criteria.where(field).gt(90));
            default      -> log.warn("[MONGODB] Unknown DPD bucket: {}", bucket);
        }
    }

    private void appendLoanAmountCriteria(List<Criteria> list, String range, SegmentSourceConfig config) {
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

    private String col(SegmentSourceConfig config, String logicalName) {
        return config.getColumnMappings().getOrDefault(logicalName, logicalName);
    }

    private String toCamelCase(String s) {
        StringBuilder sb = new StringBuilder();
        boolean nextUpper = false;
        for (char c : s.toCharArray()) {
            if (c == '_') nextUpper = true;
            else { sb.append(nextUpper ? Character.toUpperCase(c) : c); nextUpper = false; }
        }
        return sb.toString();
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

    private String docStr(Document doc, String key)    { Object v = doc.get(key); return v != null ? v.toString() : null; }
    private BigDecimal docDec(Document doc, String key) {
        Object v = doc.get(key);
        if (v == null) return null;
        try { return new BigDecimal(v.toString()); } catch (Exception e) { return null; }
    }
    private Boolean docBool(Document doc, String key)  {
        Object v = doc.get(key);
        if (v instanceof Boolean b) return b;
        if (v instanceof Number n) return n.intValue() != 0;
        return false;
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
