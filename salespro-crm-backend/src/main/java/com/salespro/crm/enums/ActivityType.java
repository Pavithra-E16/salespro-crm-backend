package com.salespro.crm.enums;

/**
 * Kinds of follow-up. Must match the MySQL
 * enum('CALL','MEETING','EMAIL','TASK') on activities.type.
 */
public enum ActivityType {
    CALL,
    MEETING,
    EMAIL,
    TASK
}
