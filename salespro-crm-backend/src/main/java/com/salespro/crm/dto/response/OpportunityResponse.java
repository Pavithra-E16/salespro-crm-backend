package com.salespro.crm.dto.response;

import com.salespro.crm.entity.Opportunity;
import com.salespro.crm.enums.OpportunityStage;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** What the API returns for an opportunity. */
public record OpportunityResponse(
        Long id,
        String title,
        String description,
        BigDecimal amount,
        OpportunityStage stage,
        LocalDate expectedCloseDate,
        LocalDateTime closedAt,
        CustomerSummaryResponse customer,
        UserSummaryResponse assignedTo,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {

    /** Call inside the loading transaction: the relations are lazy. */
    public static OpportunityResponse from(Opportunity opportunity) {
        return new OpportunityResponse(
                opportunity.getId(),
                opportunity.getTitle(),
                opportunity.getDescription(),
                opportunity.getAmount(),
                opportunity.getStage(),
                opportunity.getExpectedCloseDate(),
                opportunity.getClosedAt(),
                CustomerSummaryResponse.from(opportunity.getCustomer()),
                UserSummaryResponse.from(opportunity.getAssignedTo()),
                opportunity.getCreatedAt(),
                opportunity.getUpdatedAt()
        );
    }
}
