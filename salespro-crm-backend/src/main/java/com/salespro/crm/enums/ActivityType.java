package com.salespro.crm.enums;

/**
 * Kinds of follow-up. Must match the PostgreSQL
 * CHECK (... IN ('CALL','MEETING','EMAIL','TASK')) on activities.type.
 */
public enum ActivityType {
    CALL,
    MEETING,
    EMAIL,
    TASK
}
