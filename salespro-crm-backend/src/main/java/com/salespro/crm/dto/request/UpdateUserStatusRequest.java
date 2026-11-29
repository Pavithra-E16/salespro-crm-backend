package com.salespro.crm.dto.request;

import jakarta.validation.constraints.NotNull;

/**
 * Body of PATCH /api/users/{id}/status.
 *
 * Users are never deleted, because leads, opportunities and activities
 * reference them via foreign keys. They are deactivated instead, which
 * preserves history.
 */
public record UpdateUserStatusRequest(

        @NotNull(message = "active is required (true or false)")
        Boolean active
) {
}
