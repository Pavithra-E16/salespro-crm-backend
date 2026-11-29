package com.salespro.crm.dto.request;

import jakarta.validation.constraints.Size;

/**
 * Body of POST /api/leads/{id}/convert.
 *
 * Entirely optional: name, email, phone and company are copied from the
 * lead. These fields let the caller supply the address details that a
 * lead record has no room for. Send an empty body {} to accept the
 * copied values as they are.
 */
public record ConvertLeadRequest(

        String address,

        @Size(max = 100, message = "City must not exceed 100 characters")
        String city,

        @Size(max = 100, message = "State must not exceed 100 characters")
        String state,

        @Size(max = 100, message = "Country must not exceed 100 characters")
        String country
) {
}
