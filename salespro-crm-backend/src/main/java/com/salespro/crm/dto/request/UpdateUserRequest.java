package com.salespro.crm.dto.request;

import com.salespro.crm.enums.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Body of PUT /api/users/{id}.
 *
 * Password is optional here: send it only to reset the user's password,
 * leave it out to keep the existing one.
 */
public record UpdateUserRequest(

        @NotBlank(message = "Full name is required")
        @Size(max = 100, message = "Full name must not exceed 100 characters")
        String fullName,

        @NotBlank(message = "Email is required")
        @Email(message = "Email must be a valid address")
        @Size(max = 150, message = "Email must not exceed 150 characters")
        String email,

        @NotNull(message = "Role is required (ADMIN or SALES)")
        Role role,

        @Size(min = 8, max = 72, message = "Password must be between 8 and 72 characters")
        String password
) {
}
