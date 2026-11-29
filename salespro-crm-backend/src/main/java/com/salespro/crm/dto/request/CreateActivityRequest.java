package com.salespro.crm.dto.request;

import com.salespro.crm.enums.ActivityType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

/**
 * Body of POST /api/activities.
 *
 * Exactly one of leadId or customerId must be supplied. That cannot be
 * expressed with field-level annotations, so the service checks it and
 * the chk_activity_owner database constraint backs it up.
 *
 * dueDate is deliberately allowed to be in the past: a call that was
 * logged late, or data imported from another system, has to be
 * recordable, and an already-overdue follow-up is a legitimate state.
 */
public record CreateActivityRequest(

        @NotBlank(message = "Title is required")
        @Size(max = 150, message = "Title must not exceed 150 characters")
        String title,

        String description,

        @NotNull(message = "Type is required (CALL, MEETING, EMAIL or TASK)")
        ActivityType type,

        @NotNull(message = "Due date is required")
        LocalDateTime dueDate,

        /** Supply this OR customerId, never both, never neither. */
        Long leadId,

        /** Supply this OR leadId, never both, never neither. */
        Long customerId,

        /** Optional id of the employee responsible for the follow-up. */
        Long assignedToId
) {
}
