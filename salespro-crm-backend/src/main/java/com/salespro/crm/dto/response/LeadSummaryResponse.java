package com.salespro.crm.dto.response;

import com.salespro.crm.entity.Lead;
import com.salespro.crm.enums.LeadStatus;

/** A slim view of a lead, for embedding in activity responses. */
public record LeadSummaryResponse(
        Long id,
        String firstName,
        String lastName,
        String company,
        LeadStatus status
) {

    public static LeadSummaryResponse from(Lead lead) {
        if (lead == null) {
            return null;
        }
        return new LeadSummaryResponse(
                lead.getId(),
                lead.getFirstName(),
                lead.getLastName(),
                lead.getCompany(),
                lead.getStatus()
        );
    }
}
