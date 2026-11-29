package com.salespro.crm.service;

import com.salespro.crm.dto.request.CreateUserRequest;
import com.salespro.crm.dto.request.UpdateUserRequest;
import com.salespro.crm.dto.response.PageResponse;
import com.salespro.crm.dto.response.UserResponse;
import com.salespro.crm.enums.Role;
import org.springframework.data.domain.Pageable;

/**
 * User management use cases.
 *
 * The controller depends on this interface, not on the implementation,
 * which keeps the web layer free of business logic and makes the
 * service easy to mock in tests.
 */
public interface UserService {

    UserResponse createUser(CreateUserRequest request);

    PageResponse<UserResponse> getUsers(String search, Role role, Boolean active, Pageable pageable);

    UserResponse getUserById(Long id);

    UserResponse updateUser(Long id, UpdateUserRequest request);

    UserResponse updateStatus(Long id, Boolean active);
}
