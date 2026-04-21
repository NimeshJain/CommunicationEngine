package com.nbfc.comm.router.adapter.email;

/**
 * Unchecked exception thrown by {@link SmtpEmailAdapter} when an SMTP
 * dispatch fails or the circuit breaker is open.
 */
public class EmailException extends RuntimeException {

    public EmailException(String message) {
        super(message);
    }

    public EmailException(String message, Throwable cause) {
        super(message, cause);
    }
}
