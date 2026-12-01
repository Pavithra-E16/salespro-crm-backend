package com.salespro.crm.enums;

/**
 * Sales pipeline stages. Must match the PostgreSQL
 * CHECK (... IN ('PROSPECTING','PROPOSAL','NEGOTIATION','WON','LOST'))
 * on opportunities.stage.
 */
public enum OpportunityStage {
    PROSPECTING,
    PROPOSAL,
    NEGOTIATION,
    WON,
    LOST;

    /** WON and LOST are closed; the rest are still in play. */
    public boolean isClosed() {
        return this == WON || this == LOST;
    }

    /** Only WON deals count towards revenue on the dashboard. */
    public boolean isWon() {
        return this == WON;
    }
}
