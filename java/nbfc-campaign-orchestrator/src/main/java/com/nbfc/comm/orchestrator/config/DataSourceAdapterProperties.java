package com.nbfc.comm.orchestrator.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.HashMap;
import java.util.Map;

/**
 * Externalized configuration for the customer-segment data source adapter.
 *
 * <p>Bind via {@code application.yml}:
 * <pre>
 * customer-segment:
 *   adapter: postgresql        # mock | postgresql | mysql | oracle | mongodb | cassandra
 *   page-size: 10000
 *   source:
 *     jdbc-url: jdbc:postgresql://host:5432/lms_db
 *     username: lms_user
 *     password: lms_pass
 *     driver-class-name: org.postgresql.Driver
 *     table-name: loan_accounts
 *     column-mappings:
 *       customerId:        customer_id
 *       mobile:            mobile_number
 *       email:             email_address
 *       activeLoanId:      loan_id
 *       emiAmount:         emi_amount
 *       nextDueDate:       next_due_date
 *       outstandingAmount: outstanding_principal
 *       currentDpd:        dpd_days
 *       smsConsent:        sms_opt_in
 *       whatsappConsent:   wa_opt_in
 *       emailConsent:      email_opt_in
 *       ivrConsent:        ivr_opt_in
 *       isDnd:             is_dnd
 *       riskGrade:         risk_grade
 *       branchCode:        branch_code
 *       productType:       product_type
 *       loanStatus:        loan_status
 *       geography:         geography
 *     mongo-uri: mongodb://localhost:27017
 *     mongo-database: lms
 *     mongo-collection: customers
 * </pre>
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "customer-segment")
public class DataSourceAdapterProperties {

    /**
     * Which adapter to activate.
     * Supported values: {@code mock}, {@code postgresql}, {@code mysql},
     * {@code oracle}, {@code mongodb}, {@code cassandra}.
     */
    private String adapter = "mock";

    /** Default page size for paginated customer fetching. */
    private int pageSize = 10_000;

    /** Source database / collection connection details. */
    private Source source = new Source();

    @Data
    public static class Source {

        // ── JDBC (PostgreSQL / MySQL / Oracle) ─────────────────────────────

        /** JDBC connection URL, e.g. {@code jdbc:postgresql://host:5432/db}. */
        private String jdbcUrl;

        /** Database username. */
        private String username;

        /** Database password. */
        private String password;

        /**
         * Fully-qualified JDBC driver class name.
         * Defaults to the PostgreSQL driver; override for MySQL / Oracle.
         */
        private String driverClassName = "org.postgresql.Driver";

        /**
         * Source table name (schema-qualified if necessary),
         * e.g. {@code loan_accounts} or {@code lms_owner.loan_accounts}.
         */
        private String tableName = "loan_accounts";

        /**
         * Mapping from logical {@link com.nbfc.comm.orchestrator.domain.CustomerRecord}
         * field names to the actual column names in the source table / document.
         *
         * <p>Default mappings use snake_case matching the canonical column names.
         * Override any entry whose source column name differs.
         */
        private Map<String, String> columnMappings = defaultMappings();

        // ── MongoDB ────────────────────────────────────────────────────────

        /** MongoDB connection URI, e.g. {@code mongodb://host:27017}. */
        private String mongoUri;

        /** MongoDB database name. */
        private String mongoDatabase;

        /** MongoDB collection name containing customer documents. */
        private String mongoCollection = "customers";

        // ── Helpers ────────────────────────────────────────────────────────

        /**
         * Resolve the physical column name for a given logical field name.
         * Falls back to the logical name itself if no mapping is configured.
         *
         * @param logicalName logical CustomerRecord field name (camelCase)
         * @return physical column / field name to use in query
         */
        public String col(String logicalName) {
            return columnMappings.getOrDefault(logicalName, logicalName);
        }

        private static Map<String, String> defaultMappings() {
            Map<String, String> m = new HashMap<>();
            m.put("customerId",        "customer_id");
            m.put("mobile",            "mobile");
            m.put("email",             "email");
            m.put("activeLoanId",      "active_loan_id");
            m.put("emiAmount",         "emi_amount");
            m.put("nextDueDate",       "next_due_date");
            m.put("outstandingAmount", "outstanding_amount");
            m.put("currentDpd",        "current_dpd");
            m.put("smsConsent",        "sms_consent");
            m.put("whatsappConsent",   "wa_consent");
            m.put("emailConsent",      "email_consent");
            m.put("ivrConsent",        "ivr_consent");
            m.put("pushConsent",       "push_consent");
            m.put("isDnd",             "is_dnd");
            m.put("riskGrade",         "risk_grade");
            m.put("branchCode",        "branch_code");
            m.put("productType",       "product_type");
            m.put("loanStatus",        "loan_status");
            m.put("geography",         "geography");
            return m;
        }
    }
}
