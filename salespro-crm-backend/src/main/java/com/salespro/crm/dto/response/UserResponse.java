package com.salespro.crm.dto.response;

import com.salespro.crm.entity.User;
import com.salespro.crm.enums.Role;

import java.time.LocalDateTime;

/**
 * What the API returns for a user.
 *
 * There is deliberately no password field. Because the controller
 * returns this record and never the User entity, the BCrypt hash
 * cannot leak into a response by accident.
 */
public record UserResponse(
        Long id,
        String fullName,
        String email,
        Role role,
        Boolean active,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {

    public static UserResponse from(User user) {
        return new UserResponse(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getRole(),
                user.getActive(),
                user.getCreatedAt(),
                user.getUpdatedAt()
        );
    }
}
