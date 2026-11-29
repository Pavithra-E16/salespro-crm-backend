package com.salespro.crm.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Body of PUT /api/leads/{id}.
 *
 * Status is not editable here: it changes through
 * PATCH /api/leads/{id}/status, which keeps the status rules in one
 * place and stops a plain edit from silently marking a lead CONVERTED.
 */
public record UpdateLeadRequest(

        @NotBlank(message = "First name is required")
        @Size(max = 100, message = "First name must not exceed 100 characters")
        String firstName,

        @Size(max = 100, message = "Last name must not exceed 100 characters")
        String lastName,

        @Email(message = "Email must be a valid address")
        @Size(max = 150, message = "Email must not exceed 150 characters")
        String email,

        @Pattern(regexp = "^$|^[+]?[0-9 ()-]{7,20}$",
                message = "Phone may contain only digits, spaces, +, - and brackets, 7 to 20 characters")
        @Size(max = 20, message = "Phone must not exceed 20 characters")
        String phone,

        @Size(max = 150, message = "Company must not exceed 150 characters")
        String company,

        @Size(max = 100, message = "Source must not exceed 100 characters")
        String source,

        String notes,

        Long assignedToId
) {
}
