package com.salespro.crm.dto.request;

import com.salespro.crm.enums.OpportunityStage;
import jakarta.validation.constraints.NotNull;

/** Body of PATCH /api/opportunities/{id}/stage. */
public record UpdateOpportunityStageRequest(

        @NotNull(message = "Stage is required (PROSPECTING, PROPOSAL, NEGOTIATION, WON or LOST)")
        OpportunityStage stage
) {
}
