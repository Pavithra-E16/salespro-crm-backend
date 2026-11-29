package com.salespro.crm.dto.response;

import com.salespro.crm.entity.Activity;
import com.salespro.crm.enums.ActivityStatus;
import com.salespro.crm.enums.ActivityType;

import java.time.LocalDateTime;

/**
 * What the API returns for an activity.
 *
 * Exactly one of lead or customer is populated. overdue is computed on
 * the fly rather than stored, so it is never out of date.
 */
public record ActivityResponse(
        Long id,
        String title,
        String description,
        ActivityType type,
        ActivityStatus status,
        LocalDateTime dueDate,
        LocalDateTime completedAt,
        boolean overdue,
        LeadSummaryResponse lead,
        CustomerSummaryResponse customer,
        UserSummaryResponse assignedTo,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {

    /** Call inside the loading transaction: the relations are lazy. */
    public static ActivityResponse from(Activity activity) {
        return new ActivityResponse(
                activity.getId(),
                activity.getTitle(),
                activity.getDescription(),
                activity.getType(),
                activity.getStatus(),
                activity.getDueDate(),
                activity.getCompletedAt(),
                activity.isOverdue(),
                LeadSummaryResponse.from(activity.getLead()),
                CustomerSummaryResponse.from(activity.getCustomer()),
                UserSummaryResponse.from(activity.getAssignedTo()),
                activity.getCreatedAt(),
                activity.getUpdatedAt()
        );
    }
}
