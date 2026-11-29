package com.salespro.crm.dto.request;

import com.salespro.crm.enums.OpportunityStage;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Body of POST /api/opportunities. */
public record CreateOpportunityRequest(

        @NotBlank(message = "Opportunity name is required")
        @Size(max = 150, message = "Opportunity name must not exceed 150 characters")
        String title,

        String description,

        @NotNull(message = "Customer is required")
        Long customerId,

        /**
         * inclusive = false makes this "strictly greater than zero",
         * matching the chk_opportunity_amount_positive database constraint.
         * Digits matches the decimal(12,2) column.
         */
        @NotNull(message = "Amount is required")
        @DecimalMin(value = "0.00", inclusive = false, message = "Amount must be greater than zero")
        @Digits(integer = 10, fraction = 2,
                message = "Amount may have at most 10 digits before and 2 after the decimal point")
        BigDecimal amount,

        /**
         * Optional, but a new deal cannot be planned to close in the past.
         * Updates deliberately allow past dates, because real deals slip
         * and the record has to be able to reflect that.
         */
        @FutureOrPresent(message = "Expected close date cannot be in the past")
        LocalDate expectedCloseDate,

        /** Optional. Defaults to PROSPECTING. */
        OpportunityStage stage,

        /** Optional id of the sales employee who owns this deal. */
        Long assignedToId
) {
}
