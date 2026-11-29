package com.salespro.crm.dto.request;

import com.salespro.crm.enums.ActivityStatus;
import jakarta.validation.constraints.NotNull;

/**
 * Body of PATCH /api/activities/{id}/status.
 *
 * Covers cancelling a follow-up and reopening one, which the dedicated
 * /complete endpoint does not. Setting COMPLETED here behaves exactly
 * like calling /complete.
 */
public record UpdateActivityStatusRequest(

        @NotNull(message = "Status is required (PENDING, COMPLETED or CANCELLED)")
        ActivityStatus status
) {
}
