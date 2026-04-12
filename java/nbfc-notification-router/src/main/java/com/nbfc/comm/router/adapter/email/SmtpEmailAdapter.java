package com.nbfc.comm.router.adapter.email;

import com.nbfc.comm.router.domain.NotificationEvent;
import com.nbfc.comm.router.service.ChannelConfigCacheService;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Adapter that dispatches transactional email via SMTP.
 *
 * <h3>Configuration precedence</h3>
 * <ol>
 *   <li>DB {@code channel_configs} row for channel {@code "email"}
 *       (keys: {@code host}, {@code port}, {@code username}, {@code password},
 *       {@code auth}, {@code starttls}, {@code sender_address},
 *       {@code sender_name})</li>
 *   <li>YAML {@code spring.mail.*} / {@code email.sender.*} properties
 *       (static fallback for local dev)</li>
 * </ol>
 *
 * <p>The {@link JavaMailSenderImpl} is built dynamically from live config and
 * cached in memory.  It is transparently rebuilt whenever SMTP credentials
 * change (detected via a config fingerprint on each call).
 *
 * <p>Each call is protected by the {@code smtp-email} Resilience4j circuit breaker.
 */
@Slf4j
@Service
public class SmtpEmailAdapter {

    // YAML fallbacks — used when DB config is absent (local dev / first boot)
    @Value("${spring.mail.host:localhost}")
    private String fallbackHost;

    @Value("${spring.mail.port:1025}")
    private int fallbackPort;

    @Value("${spring.mail.username:}")
    private String fallbackUsername;

    @Value("${spring.mail.password:}")
    private String fallbackPassword;

    @Value("${spring.mail.properties.mail.smtp.auth:false}")
    private String fallbackAuth;

    @Value("${spring.mail.properties.mail.smtp.starttls.enable:false}")
    private String fallbackStarttls;

    @Value("${email.sender.address:notifications@nbfc.internal}")
    private String fallbackSenderAddress;

    @Value("${email.sender.name:NBFC Notifications}")
    private String fallbackSenderName;

    private final ChannelConfigCacheService configCache;

    /**
     * Cached {@link JavaMailSenderImpl} with its configuration fingerprint.
     * Rebuilt automatically when SMTP credentials change.
     */
    private final AtomicReference<CachedMailSender> senderRef = new AtomicReference<>();

    public SmtpEmailAdapter(ChannelConfigCacheService configCache) {
        this.configCache = configCache;
    }

    // ── Public API ────────────────────────────────────────────────────────────

    /**
     * Sends a transactional HTML email for the given notification event.
     *
     * @param event the fully-populated notification event
     * @return a synthetic message ID {@code "email:<to>:<touchpoint>"}
     * @throws EmailException on any SMTP or build failure
     */
    @CircuitBreaker(name = "smtp-email", fallbackMethod = "sendEmailFallback")
    public String sendEmail(NotificationEvent event) {
        String to       = event.getEmail();
        String subject  = buildSubject(event.getTouchpoint());
        String htmlBody = buildHtmlBody(event);

        log.debug("Sending email via SMTP: to={}, touchpoint={}", to, event.getTouchpoint());

        JavaMailSenderImpl sender        = resolveMailSender();
        String             senderAddress = configCache.getString("email", "sender_address", fallbackSenderAddress);
        String             senderName    = configCache.getString("email", "sender_name",    fallbackSenderName);

        try {
            MimeMessage       message = sender.createMimeMessage();
            MimeMessageHelper helper  = new MimeMessageHelper(message, true, "UTF-8");

            helper.setFrom(senderAddress, senderName);
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(htmlBody, true);

            sender.send(message);

            String syntheticId = "email:" + to + ":" + event.getTouchpoint();
            log.info("Email dispatched via SMTP: to={}, touchpoint={}", to, event.getTouchpoint());
            return syntheticId;

        } catch (MessagingException | java.io.UnsupportedEncodingException ex) {
            log.error("SMTP send failed for to={}: {}", to, ex.getMessage(), ex);
            throw new EmailException("SMTP send failed for recipient " + to + ": " + ex.getMessage(), ex);
        }
    }

    /** Circuit-breaker fallback — rethrows so the caller routes to DLQ. */

    public String sendEmailFallback(NotificationEvent event, Throwable t) {
        log.error("SMTP circuit-breaker fallback triggered for to={}: {}", event.getEmail(), t.getMessage());
        throw new EmailException("SMTP circuit open — unable to send email to " + event.getEmail(), t);
    }

    // ── Mail sender resolution ────────────────────────────────────────────────

    /**
     * Returns the cached {@link JavaMailSenderImpl}, or rebuilds it if the SMTP
     * credentials have changed since it was last constructed.
     */
    private JavaMailSenderImpl resolveMailSender() {
        String host     = configCache.getString("email", "host",     fallbackHost);
        String portStr  = configCache.getString("email", "port",     String.valueOf(fallbackPort));
        String username = configCache.getString("email", "username", fallbackUsername);
        String password = configCache.getString("email", "password", fallbackPassword);
        String auth     = configCache.getString("email", "auth",     fallbackAuth);
        String starttls = configCache.getString("email", "starttls", fallbackStarttls);

        // Fingerprint: everything except password (we never log credentials)
        String fingerprint = host + ":" + portStr + ":" + username + ":" + auth + ":" + starttls;

        CachedMailSender cached = senderRef.get();
        if (cached != null && fingerprint.equals(cached.fingerprint())) {
            return cached.sender();
        }

        JavaMailSenderImpl sender = new JavaMailSenderImpl();
        sender.setHost(host);
        sender.setPort(Integer.parseInt(portStr));
        sender.setUsername(username);
        sender.setPassword(password);

        Properties props = sender.getJavaMailProperties();
        props.put("mail.smtp.auth",            auth);
        props.put("mail.smtp.starttls.enable", starttls);
        props.put("mail.transport.protocol",   "smtp");

        senderRef.set(new CachedMailSender(sender, fingerprint));
        log.info("[SMTP] Mail sender rebuilt: host={}:{}", host, portStr);
        return sender;
    }

    private record CachedMailSender(JavaMailSenderImpl sender, String fingerprint) {}

    // ── Subject builder ───────────────────────────────────────────────────────

    private String buildSubject(String touchpoint) {
        return switch (touchpoint) {
            case "EMI_REMINDER_7D"    -> "Your EMI is due in 7 days — NBFC";
            case "EMI_REMINDER_3D"    -> "Your EMI is due in 3 days — NBFC";
            case "EMI_REMINDER_1D"    -> "Your EMI is due tomorrow — NBFC";
            case "EMI_DUE_TODAY"      -> "Action Required: Your EMI is due today — NBFC";
            case "PAYMENT_RECEIVED"   -> "Payment Received — Thank You — NBFC";
            case "PAYMENT_FAILED"     -> "Payment Failed — Please Retry — NBFC";
            case "OVERDUE_1_7DPD"     -> "Loan Payment Overdue — NBFC";
            case "OVERDUE_8_30DPD"    -> "Urgent: Loan Payment Overdue — NBFC";
            case "OVERDUE_31_90DPD"   -> "Critical: Loan Payment Seriously Overdue — NBFC";
            case "NPA_CLASSIFICATION" -> "Important Notice: Loan Account Update — NBFC";
            case "NOC_ISSUED"         -> "Your NOC is Ready — NBFC";
            case "FORECLOSURE_REQ"    -> "Foreclosure Request Received — NBFC";
            case "SETTLEMENT_OTS"     -> "Settlement Offer — NBFC";
            case "PART_PREPAYMENT"    -> "Part Prepayment Confirmation — NBFC";
            case "INTEREST_CERT"      -> "Your Interest Certificate is Ready — NBFC";
            case "INSURANCE_RENEWAL"  -> "Loan Insurance Renewal Reminder — NBFC";
            case "RATE_CHANGE"        -> "Important: Interest Rate Change — NBFC";
            default                   -> "Important Update Regarding Your Loan — NBFC";
        };
    }

    // ── HTML body builder ─────────────────────────────────────────────────────

    private String buildHtmlBody(NotificationEvent event) {
        Map<String, String> vars = event.getPersonalizationData();
        String loanId      = vars != null ? vars.getOrDefault("loan_id",            "N/A") : "N/A";
        String emi         = vars != null ? vars.getOrDefault("emi_amount",         "N/A") : "N/A";
        String dueDate     = vars != null ? vars.getOrDefault("due_date",           "N/A") : "N/A";
        String outstanding = vars != null ? vars.getOrDefault("outstanding_amount", "N/A") : "N/A";
        String branch      = vars != null ? vars.getOrDefault("branch_code",        "")    : "";

        String bodyText = switch (event.getTouchpoint()) {
            case "EMI_REMINDER_7D", "EMI_REMINDER_3D", "EMI_REMINDER_1D" ->
                    "Your EMI of <strong>Rs. " + emi + "</strong> for Loan <strong>" + loanId +
                    "</strong> is due on <strong>" + dueDate + "</strong>.<br/><br/>" +
                    "Please ensure your account has sufficient funds before the due date.";

            case "EMI_DUE_TODAY" ->
                    "Your EMI of <strong>Rs. " + emi + "</strong> for Loan <strong>" + loanId +
                    "</strong> is due <strong>TODAY</strong>.<br/><br/>" +
                    "Pay now via your NBFC portal or mobile app to avoid penalty charges.";

            case "PAYMENT_RECEIVED" ->
                    "We have received your payment of <strong>Rs. " + emi + "</strong> " +
                    "for Loan <strong>" + loanId + "</strong>.<br/><br/>" +
                    "Outstanding balance: <strong>Rs. " + outstanding + "</strong>.<br/><br/>" +
                    "Thank you for your timely payment.";

            case "PAYMENT_FAILED" ->
                    "Your payment for Loan <strong>" + loanId + "</strong> could not be processed.<br/><br/>" +
                    "Please retry the payment via your NBFC portal or contact your branch.";

            case "OVERDUE_1_7DPD", "OVERDUE_8_30DPD", "OVERDUE_31_90DPD" ->
                    "Your loan account <strong>" + loanId + "</strong> has an outstanding overdue amount " +
                    "of <strong>Rs. " + outstanding + "</strong>.<br/><br/>" +
                    "Please pay immediately to avoid further penalties and credit score impact.";

            case "NPA_CLASSIFICATION" ->
                    "Your loan account <strong>" + loanId + "</strong> has been classified as Non-Performing Asset (NPA).<br/><br/>" +
                    "Please contact your branch or relationship manager urgently to discuss resolution options.";

            case "NOC_ISSUED" ->
                    "Your No Objection Certificate (NOC) for Loan <strong>" + loanId + "</strong> has been issued.<br/><br/>" +
                    (branch.isBlank() ? "" : "Please collect it from your branch: <strong>" + branch + "</strong>.<br/><br/>") +
                    "Alternatively, request a digital copy via the NBFC portal.";

            case "FORECLOSURE_REQ" ->
                    "We have received your foreclosure request for Loan <strong>" + loanId + "</strong>.<br/><br/>" +
                    "Outstanding amount: <strong>Rs. " + outstanding + "</strong>.<br/><br/>" +
                    "Our team will contact you within 2 business days with the foreclosure statement.";

            default ->
                    "There is an important update regarding your Loan <strong>" + loanId + "</strong>.<br/><br/>" +
                    "Please log in to your NBFC portal or contact your branch for details.";
        };

        return """
                <!DOCTYPE html>
                <html lang="en">
                <head><meta charset="UTF-8"/></head>
                <body style="font-family: Arial, sans-serif; color: #333; margin: 0; padding: 0; background: #f4f4f4;">
                  <table width="100%%" cellpadding="0" cellspacing="0" style="background: #f4f4f4; padding: 24px 0;">
                    <tr>
                      <td align="center">
                        <table width="600" cellpadding="0" cellspacing="0"
                               style="background: #fff; border-radius: 6px; overflow: hidden; box-shadow: 0 1px 4px rgba(0,0,0,0.08);">
                          <tr>
                            <td style="background: #004080; padding: 20px 32px;">
                              <span style="color: #fff; font-size: 20px; font-weight: bold;">NBFC</span>
                            </td>
                          </tr>
                          <tr>
                            <td style="padding: 32px; font-size: 15px; line-height: 1.6;">
                              <p>Dear Customer,</p>
                              <p>%s</p>
                            </td>
                          </tr>
                          <tr>
                            <td style="background: #f9f9f9; padding: 16px 32px; font-size: 12px; color: #888; border-top: 1px solid #eee;">
                              This is an automated notification from NBFC. Please do not reply to this email.
                              For support, contact <a href="mailto:support@nbfc.internal" style="color: #004080;">support@nbfc.internal</a>.
                            </td>
                          </tr>
                        </table>
                      </td>
                    </tr>
                  </table>
                </body>
                </html>
                """.formatted(bodyText);
    }
}
