package com.salespro.crm.controller;

import com.salespro.crm.dto.request.LoginRequest;
import com.salespro.crm.dto.response.ApiResponse;
import com.salespro.crm.dto.response.LoginResponse;
import com.salespro.crm.dto.response.UserResponse;
import com.salespro.crm.security.LoginAttemptService;
import com.salespro.crm.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Login and "who am I" endpoints.
 *
 * /login is the only endpoint in the application that does not require a
 * token; /me requires one and is how the React app restores the signed-in
 * user after a page refresh.
 */
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final LoginAttemptService loginAttempts;

    /**
     * POST /api/auth/login
     *
     * Brute-force throttling lives here rather than in the service
     * because it is an HTTP-level concern: it needs the client address,
     * which the service layer has no business knowing about.
     */
    @PostMapping("/login")
    public ResponseEntity<ApiResponse<LoginResponse>> login(@Valid @RequestBody LoginRequest request,
                                                            HttpServletRequest httpRequest) {
        String clientAddress = httpRequest.getRemoteAddr();
        loginAttempts.assertNotBlocked(request.email(), clientAddress);

        try {
            LoginResponse response = authService.login(request);
            loginAttempts.onSuccess(request.email(), clientAddress);
            return ResponseEntity.ok(ApiResponse.ok("Login successful", response));

        } catch (AuthenticationException ex) {
            // Counted, then rethrown so GlobalExceptionHandler still maps
            // it to the usual 401 with the same opaque message.
            loginAttempts.onFailure(request.email(), clientAddress);
            throw ex;
        }
    }

    /** GET /api/auth/me */
    @GetMapping("/me")
    public ResponseEntity<ApiResponse<UserResponse>> me() {
        return ResponseEntity.ok(
                ApiResponse.ok("Current user retrieved successfully", authService.getCurrentUser()));
    }
}
