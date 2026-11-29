package com.salespro.crm.dto.request;

import com.salespro.crm.enums.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Body of POST /api/users.
 *
 * The password arrives in plain text over HTTPS and is BCrypt-hashed in
 * the service before it ever reaches the database.
 */
public record CreateUserRequest(

        @NotBlank(message = "Full name is required")
        @Size(max = 100, message = "Full name must not exceed 100 characters")
        String fullName,

        @NotBlank(message = "Email is required")
        @Email(message = "Email must be a valid address")
        @Size(max = 150, message = "Email must not exceed 150 characters")
        String email,

        @NotBlank(message = "Password is required")
        @Size(min = 8, max = 72, message = "Password must be between 8 and 72 characters")
        String password,

        @NotNull(message = "Role is required (ADMIN or SALES)")
        Role role,

        /** Optional. Defaults to true when omitted. */
        Boolean active
) {
}
