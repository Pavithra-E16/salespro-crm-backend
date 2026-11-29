package com.salespro.crm.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Body of PUT /api/customers/{id}.
 *
 * The originating lead is not editable: it records how this customer
 * came to exist and must not be rewritten.
 */
public record UpdateCustomerRequest(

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

        String address,

        @Size(max = 100, message = "City must not exceed 100 characters")
        String city,

        @Size(max = 100, message = "State must not exceed 100 characters")
        String state,

        @Size(max = 100, message = "Country must not exceed 100 characters")
        String country
) {
}
