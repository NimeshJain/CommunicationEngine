package com.nbfc.comm.orchestrator.service.adapter;

import com.nbfc.comm.orchestrator.config.DataSourceAdapterProperties;
import com.nbfc.comm.orchestrator.domain.CustomerRecord;
import com.nbfc.comm.orchestrator.service.CustomerSegmentAdapter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.bson.Document;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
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
@RequiredArgsConstructor
@ConditionalOnProperty(name = "customer-segment.adapter", havingValue = "mongodb")
public class MongoDbCustomerSegmentAdapter implements CustomerSegmentAdapter {

    private final MongoTemplate mongoTemplate;
    private final DataSourceAdapterProperties props;

    @Override
    public String getName() { return "mongodb"; }

    @Override
    public int estimateSegmentSize(Map<String, String> filters) {
        Query query = buildQuery(filters);
        long count = mongoTemplate.count(query,
                Document.class, props.getSource().getMongoCollection());
        log.debug("[MONGODB] estimateSegmentSize count={} filters={}", count, filters);
        return (int) Math.min(count, Integer.MAX_VALUE);
    }

    @Override
    public List<CustomerRecord> fetchCustomers(Map<String, String> filters, int page, int pageSize) {
        Query query = buildQuery(filters)
                .skip((long) page * pageSize)
                .limit(pageSize);
        log.debug("[MONGODB] fetchCustomers page={} pageSize={} filters={}", page, pageSize, filters);
        List<Document> docs = mongoTemplate.find(query,
                Document.class, props.getSource().getMongoCollection());
        List<CustomerRecord> result = new ArrayList<>(docs.size());
        DataSourceAdapterProperties.Source src = props.getSource();
        for (Document doc : docs) {
            result.add(mapDoc(doc, src));
        }
        return result;
    }

    // ── Query builder ──────────────────────────────────────────────────────

    private Query buildQuery(Map<String, String> filters) {
        if (filters == null || filters.isEmpty()) return new Query();
        DataSourceAdapterProperties.Source src = props.getSource();
        List<Criteria> criteriaList = new ArrayList<>();

        filters.forEach((key, value) -> {
            if (!StringUtils.hasText(value)) return;
            switch (key) {
                case "product_type" -> criteriaList.add(Criteria.where(src.col("productType")).is(value));
                case "loan_status"  -> criteriaList.add(Criteria.where(src.col("loanStatus")).is(value));
                case "geography"    -> criteriaList.add(Criteria.where(src.col("geography")).is(value));
                case "branch"       -> criteriaList.add(Criteria.where(src.col("branchCode")).is(value));
                case "risk_grade"   -> criteriaList.add(Criteria.where(src.col("riskGrade")).is(value));
                case "dpd_bucket"   -> appendDpdCriteria(criteriaList, value, src);
                case "loan_amount"  -> appendLoanAmountCriteria(criteriaList, value, src);
                default -> log.debug("[MONGODB] Ignoring filter key={}", key);
            }
        });

        if (criteriaList.isEmpty()) return new Query();
        return new Query(new Criteria().andOperator(criteriaList.toArray(new Criteria[0])));
    }

    private void appendDpdCriteria(List<Criteria> list, String bucket,
                                    DataSourceAdapterProperties.Source src) {
        String field = src.col("currentDpd");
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
                                           DataSourceAdapterProperties.Source src) {
        String[] parts = range.split("-");
        if (parts.length == 2) {
            try {
                list.add(Criteria.where(src.col("outstandingAmount"))
                        .gte(new BigDecimal(parts[0].trim()))
                        .lte(new BigDecimal(parts[1].trim())));
            } catch (NumberFormatException e) {
                log.warn("[MONGODB] Invalid loan_amount range={}", range);
            }
        }
    }

    // ── Document → CustomerRecord mapper ──────────────────────────────────

    private CustomerRecord mapDoc(Document doc, DataSourceAdapterProperties.Source src) {
        return CustomerRecord.builder()
                .customerId(docStr(doc, src.col("customerId")))
                .mobile(docStr(doc, src.col("mobile")))
                .email(docStr(doc, src.col("email")))
                .activeLoanId(docStr(doc, src.col("activeLoanId")))
                .emiAmount(docDec(doc, src.col("emiAmount")))
                .nextDueDate(docDate(doc, src.col("nextDueDate")))
                .outstandingAmount(docDec(doc, src.col("outstandingAmount")))
                .currentDpd(docInt(doc, src.col("currentDpd")))
                .smsConsent(docBool(doc, src.col("smsConsent")))
                .whatsappConsent(docBool(doc, src.col("whatsappConsent")))
                .emailConsent(docBool(doc, src.col("emailConsent")))
                .pushConsent(docBool(doc, src.col("pushConsent")))
                .ivrConsent(docBool(doc, src.col("ivrConsent")))
                .isDnd(docBool(doc, src.col("isDnd")))
                .riskGrade(docStr(doc, src.col("riskGrade")))
                .branchCode(docStr(doc, src.col("branchCode")))
                .productType(docStr(doc, src.col("productType")))
                .loanStatus(docStr(doc, src.col("loanStatus")))
                .geography(docStr(doc, src.col("geography")))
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
