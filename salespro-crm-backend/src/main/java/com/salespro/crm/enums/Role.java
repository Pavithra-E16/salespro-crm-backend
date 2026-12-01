package com.salespro.crm.enums;

/**
 * Application roles. The names must match the PostgreSQL
 * CHECK (... IN ('ADMIN','SALES')) definition on the users.role column.
 */
public enum Role {
    ADMIN,
    SALES
}
