package com.salespro.crm.dto.response;

import com.salespro.crm.entity.User;
import com.salespro.crm.enums.Role;

/**
 * A slim view of a user, for embedding inside other responses such as
 * the assigned employee on a lead.
 *
 * Deliberately smaller than UserResponse: nested objects should not drag
 * timestamps and account status into every list payload.
 */
public record UserSummaryResponse(
        Long id,
        String fullName,
        String email,
        Role role
) {

    public static UserSummaryResponse from(User user) {
        if (user == null) {
            return null;
        }
        return new UserSummaryResponse(user.getId(), user.getFullName(), user.getEmail(), user.getRole());
    }
}
