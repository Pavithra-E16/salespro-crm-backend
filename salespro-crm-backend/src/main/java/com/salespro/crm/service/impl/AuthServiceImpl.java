package com.salespro.crm.service.impl;

import com.salespro.crm.dto.request.LoginRequest;
import com.salespro.crm.dto.response.LoginResponse;
import com.salespro.crm.dto.response.UserResponse;
import com.salespro.crm.entity.User;
import com.salespro.crm.exception.ResourceNotFoundException;
import com.salespro.crm.repository.UserRepository;
import com.salespro.crm.security.CrmUserPrincipal;
import com.salespro.crm.security.JwtTokenProvider;
import com.salespro.crm.service.AuthService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthServiceImpl.class);

    private final AuthenticationManager authenticationManager;
    private final JwtTokenProvider tokenProvider;
    private final UserRepository userRepository;

    @Override
    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        String email = request.email().trim().toLowerCase();

        // Delegating to the AuthenticationManager means the BCrypt
        // comparison, the disabled-account check and the timing-safe
        // failure handling all come from Spring Security rather than
        // being hand-rolled here.
        // A failure throws an AuthenticationException, which
        // GlobalExceptionHandler turns into a 401 or 403.
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(email, request.password()));

        CrmUserPrincipal principal = (CrmUserPrincipal) authentication.getPrincipal();
        String token = tokenProvider.generateToken(principal);

        log.info("Login succeeded for user id={} role={}", principal.getId(), principal.getRole());

        User user = userRepository.findById(principal.getId())
                .orElseThrow(() -> new ResourceNotFoundException("User", principal.getId()));

        return LoginResponse.of(token, tokenProvider.getExpirationMs(), UserResponse.from(user));
    }

    @Override
    @Transactional(readOnly = true)
    public UserResponse getCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();

        if (authentication == null || !(authentication.getPrincipal() instanceof CrmUserPrincipal principal)) {
            // Should be unreachable: /api/auth/me requires authentication.
            throw new ResourceNotFoundException("No authenticated user on this request");
        }

        // Read fresh from the database so the response reflects any
        // change made since the token was issued.
        return userRepository.findById(principal.getId())
                .map(UserResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException("User", principal.getId()));
    }
}
