package com.salespro.crm.exception;

/**
 * Thrown when a request is well-formed but breaks a CRM business rule,
 * for example converting a lead that is already converted.
 * Maps to HTTP 409.
 */
public class BusinessRuleException extends RuntimeException {

    public BusinessRuleException(String message) {
        super(message);
    }
}
