package com.salespro.crm.dto.request;

import com.salespro.crm.enums.LeadStatus;
import jakarta.validation.constraints.NotNull;

/**
 * Body of PATCH /api/leads/{id}/status.
 *
 * CONVERTED cannot be set here. Becoming a customer must go through
 * POST /api/leads/{id}/convert so that the customer record is actually
 * created in the same transaction.
 */
public record UpdateLeadStatusRequest(

        @NotNull(message = "Status is required (NEW, CONTACTED, QUALIFIED or LOST)")
        LeadStatus status
) {
}
