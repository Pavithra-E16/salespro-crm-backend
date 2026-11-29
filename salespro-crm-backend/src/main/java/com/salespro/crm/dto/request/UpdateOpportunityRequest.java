package com.salespro.crm.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Body of PUT /api/opportunities/{id}.
 *
 * Stage is not editable here: it changes through
 * PATCH /api/opportunities/{id}/stage, so pipeline movements are a
 * deliberate action rather than a side effect of editing a description.
 *
 * Unlike creation, expectedCloseDate may be in the past: a deal that
 * slipped needs to be recordable as it actually happened.
 */
public record UpdateOpportunityRequest(

        @NotBlank(message = "Opportunity name is required")
        @Size(max = 150, message = "Opportunity name must not exceed 150 characters")
        String title,

        String description,

        @NotNull(message = "Customer is required")
        Long customerId,

        @NotNull(message = "Amount is required")
        @DecimalMin(value = "0.00", inclusive = false, message = "Amount must be greater than zero")
        @Digits(integer = 10, fraction = 2,
                message = "Amount may have at most 10 digits before and 2 after the decimal point")
        BigDecimal amount,

        LocalDate expectedCloseDate,

        Long assignedToId
) {
}
