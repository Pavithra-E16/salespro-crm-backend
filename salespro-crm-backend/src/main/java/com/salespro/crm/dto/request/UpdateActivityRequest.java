package com.salespro.crm.dto.request;

import com.salespro.crm.enums.ActivityType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

/**
 * Body of PUT /api/activities/{id}.
 *
 * Status is not editable here: it changes through
 * PATCH /api/activities/{id}/complete or
 * PATCH /api/activities/{id}/status, which keeps the completion
 * timestamp rules in one place.
 */
public record UpdateActivityRequest(

        @NotBlank(message = "Title is required")
        @Size(max = 150, message = "Title must not exceed 150 characters")
        String title,

        String description,

        @NotNull(message = "Type is required (CALL, MEETING, EMAIL or TASK)")
        ActivityType type,

        @NotNull(message = "Due date is required")
        LocalDateTime dueDate,

        Long leadId,

        Long customerId,

        Long assignedToId
) {
}
