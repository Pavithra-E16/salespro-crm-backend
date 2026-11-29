package com.salespro.crm.controller;

import com.salespro.crm.dto.request.CreateUserRequest;
import com.salespro.crm.dto.request.UpdateUserRequest;
import com.salespro.crm.dto.request.UpdateUserStatusRequest;
import com.salespro.crm.dto.response.ApiResponse;
import com.salespro.crm.dto.response.PageResponse;
import com.salespro.crm.dto.response.UserResponse;
import com.salespro.crm.enums.Role;
import com.salespro.crm.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * User management endpoints.
 *
 * The controller only translates HTTP to service calls: no business
 * logic lives here.
 *
 * The class-level @PreAuthorize restricts every endpoint below to ADMIN,
 * because managing accounts is an administrator task. A SALES user
 * calling any of them receives 403.
 */
@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class UserController {

    private final UserService userService;

    /** POST /api/users -> 201 Created */
    @PostMapping
    public ResponseEntity<ApiResponse<UserResponse>> create(@Valid @RequestBody CreateUserRequest request) {
        UserResponse created = userService.createUser(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("User created successfully", created));
    }

    /**
     * GET /api/users
     * Supports search, role, active, page, size and sort query parameters.
     * Example: /api/users?role=SALES&amp;page=0&amp;size=10&amp;sort=fullName,asc
     */
    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<UserResponse>>> list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Role role,
            @RequestParam(required = false) Boolean active,
            @PageableDefault(size = 20, sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {

        PageResponse<UserResponse> page = userService.getUsers(search, role, active, pageable);
        return ResponseEntity.ok(ApiResponse.ok("Users retrieved successfully", page));
    }

    /** GET /api/users/{id} */
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<UserResponse>> getById(@PathVariable Long id) {
        return ResponseEntity.ok(
                ApiResponse.ok("User retrieved successfully", userService.getUserById(id)));
    }

    /** PUT /api/users/{id} */
    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<UserResponse>> update(@PathVariable Long id,
                                                            @Valid @RequestBody UpdateUserRequest request) {
        return ResponseEntity.ok(
                ApiResponse.ok("User updated successfully", userService.updateUser(id, request)));
    }

    /** PATCH /api/users/{id}/status -> activate or deactivate */
    @PatchMapping("/{id}/status")
    public ResponseEntity<ApiResponse<UserResponse>> updateStatus(
            @PathVariable Long id,
            @Valid @RequestBody UpdateUserStatusRequest request) {

        UserResponse updated = userService.updateStatus(id, request.active());
        String message = request.active() ? "User activated successfully" : "User deactivated successfully";
        return ResponseEntity.ok(ApiResponse.ok(message, updated));
    }
}
