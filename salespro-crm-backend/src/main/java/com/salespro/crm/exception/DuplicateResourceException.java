package com.salespro.crm.exception;

/**
 * Thrown when a record would violate a uniqueness rule, for example
 * registering a user with an email that already exists. Maps to HTTP 409.
 */
public class DuplicateResourceException extends RuntimeException {

    public DuplicateResourceException(String message) {
        super(message);
    }
}
