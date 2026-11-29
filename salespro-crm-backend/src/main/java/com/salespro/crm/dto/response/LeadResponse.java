package com.salespro.crm.dto.response;

import com.salespro.crm.entity.Lead;
import com.salespro.crm.enums.LeadStatus;

import java.time.LocalDateTime;

/**
 * What the API returns for a lead.
 *
 * convertedCustomer is populated only for leads that were converted. It
 * comes from the inverse side of the relationship, so no extra column
 * exists on the leads table.
 */
public record LeadResponse(
        Long id,
        String firstName,
        String lastName,
        String company,
        String email,
        String phone,
        String source,
        LeadStatus status,
        String notes,
        UserSummaryResponse assignedTo,
        CustomerSummaryResponse convertedCustomer,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {

    /**
     * Must be called inside the transaction that loaded the lead,
     * because assignedTo and convertedCustomer are lazy associations.
     */
    public static LeadResponse from(Lead lead) {
        return new LeadResponse(
                lead.getId(),
                lead.getFirstName(),
                lead.getLastName(),
                lead.getCompany(),
                lead.getEmail(),
                lead.getPhone(),
                lead.getSource(),
                lead.getStatus(),
                lead.getNotes(),
                UserSummaryResponse.from(lead.getAssignedTo()),
                CustomerSummaryResponse.from(lead.getConvertedCustomer()),
                lead.getCreatedAt(),
                lead.getUpdatedAt()
        );
    }
}
