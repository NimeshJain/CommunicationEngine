package com.nbfc.comm.router.adapter.sinch;

/**
 * Unchecked exception thrown by Sinch adapter classes when an API call fails
 * or returns an unexpected response.
 *
 * <p>Instances of this exception are intended to propagate through the
 * Resilience4j circuit-breaker so that failures are recorded correctly.
 */
public class SinchException extends RuntimeException {

    public SinchException(String message) {
        super(message);
    }

    public SinchException(String message, Throwable cause) {
        super(message, cause);
    }
}
