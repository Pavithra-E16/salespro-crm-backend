package com.salespro.crm.dto.request;

import com.salespro.crm.enums.LeadStatus;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Body of POST /api/leads.
 *
 * Only firstName is mandatory, mirroring the database where every other
 * lead column is nullable: a lead often starts as little more than a
 * name and a phone number.
 */
public record CreateLeadRequest(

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

        /** Optional. Defaults to NEW when omitted. CONVERTED is rejected. */
        LeadStatus status,

        /** Optional id of the sales employee who owns this lead. */
        Long assignedToId
) {
}
