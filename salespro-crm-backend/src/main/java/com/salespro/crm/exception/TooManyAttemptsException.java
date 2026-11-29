package com.salespro.crm.exception;

/**
 * Thrown when a client has failed too many logins in a short window.
 * Maps to HTTP 429 Too Many Requests.
 */
public class TooManyAttemptsException extends RuntimeException {

    public TooManyAttemptsException(String message) {
        super(message);
    }
}
