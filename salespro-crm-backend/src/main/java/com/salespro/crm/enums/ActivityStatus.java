package com.salespro.crm.enums;

/**
 * Follow-up state. Must match the PostgreSQL
 * CHECK (... IN ('PENDING','COMPLETED','CANCELLED')) on activities.status.
 *
 * An activity is overdue when it is still PENDING and its due date has
 * passed; overdue is therefore derived, not stored.
 */
public enum ActivityStatus {
    PENDING,
    COMPLETED,
    CANCELLED
}
