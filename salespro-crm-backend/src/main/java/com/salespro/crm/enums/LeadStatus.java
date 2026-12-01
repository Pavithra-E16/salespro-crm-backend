package com.salespro.crm.enums;

/**
 * Lifecycle of a lead. Must match the PostgreSQL
 * CHECK (... IN ('NEW','CONTACTED','QUALIFIED','LOST','CONVERTED')) on leads.status.
 *
 * CONVERTED is terminal: it is set by the conversion endpoint and a lead
 * in that state can never be converted again.
 */
public enum LeadStatus {
    NEW,
    CONTACTED,
    QUALIFIED,
    LOST,
    CONVERTED
}
