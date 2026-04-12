package com.nbfc.comm.router.adapter.ivr;

/**
 * Unchecked exception thrown by {@link IvrAdapter} when an outbound IVR call
 * cannot be initiated or the circuit breaker is open.
 */
public class IvrException extends RuntimeException {

    public IvrException(String message) {
        super(message);
    }

    public IvrException(String message, Throwable cause) {
        super(message, cause);
    }
}
