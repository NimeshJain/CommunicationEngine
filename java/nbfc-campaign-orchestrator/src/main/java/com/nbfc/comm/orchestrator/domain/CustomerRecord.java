package com.nbfc.comm.orchestrator.domain;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Value object representing a customer row fetched from the configured data-source
 * adapter (Cassandra, PostgreSQL, MySQL, Oracle, MongoDB or mock).
 *
 * <p>This is a plain POJO — it is NOT bound to any persistence framework entity.
 * Mapping from raw rows/documents to this record is done inside each
 * {@link com.nbfc.comm.orchestrator.service.CustomerSegmentAdapter} implementation.
 *
 * <p>Consent flags ({@code smsConsent}, {@code whatsappConsent}, {@code emailConsent},
 * {@code pushConsent}, {@code ivrConsent}) and the DND flag ({@code isDnd}) are
 * checked in {@link com.nbfc.comm.orchestrator.service.CampaignOrchestratorService}
 * before a {@link NotificationEvent} is emitted for each channel.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CustomerRecord {

    /** Unique customer identifier — partition key in Cassandra. */
    private String customerId;

    /** Mobile number in E.164 format. */
    private String mobile;

    /** Email address; may be null. */
    private String email;

    /** Current active loan account ID. */
    private String activeLoanId;

    /** Monthly EMI amount. */
    private BigDecimal emiAmount;

    /** Next EMI due date. */
    private LocalDate nextDueDate;

    /** Total outstanding principal + interest. */
    private BigDecimal outstandingAmount;

    /** Days Past Due as of last refresh. */
    private Integer currentDpd;

    /** Whether the customer has opted in to SMS communications. */
    private Boolean smsConsent;

    /** Whether the customer has opted in to WhatsApp communications. */
    private Boolean whatsappConsent;

    /** Whether the customer has opted in to email communications. */
    private Boolean emailConsent;

    /** Whether the customer has opted in to push notifications. */
    private Boolean pushConsent;

    /** Whether the customer has opted in to IVR (outbound call) communications. */
    private Boolean ivrConsent;

    /**
     * Do Not Disturb flag — when {@code true} no channel is eligible regardless
     * of individual consent flags.
     */
    private Boolean isDnd;

    /** Firebase / APNs device token for push notifications; may be null. */
    private String deviceToken;

    /** Internal risk grade: A, B, C, D. */
    private String riskGrade;

    /** Branch code where the loan was originated, e.g. BLR_001. */
    private String branchCode;

    /** Loan product type, e.g. HOME_LOAN, PERSONAL_LOAN, AUTO_LOAN. */
    private String productType;

    /** Current loan status, e.g. ACTIVE, CLOSED, NPA. */
    private String loanStatus;

    /** Geographic zone: NORTH, SOUTH, EAST, WEST. */
    private String geography;
}
