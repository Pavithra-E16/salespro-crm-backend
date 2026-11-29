package com.salespro.crm.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.salespro.crm.dto.response.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * Returns 401 when a protected endpoint is called without a valid token.
 *
 * Needed because Spring Security's default behaviour is an HTML error
 * page or a WWW-Authenticate challenge, neither of which a React client
 * can parse. This writes the same {@code ApiResponse} envelope the rest
 * of the API uses.
 */
@Component
@RequiredArgsConstructor
public class JwtAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final ObjectMapper objectMapper;

    @Override
    public void commence(HttpServletRequest request,
                         HttpServletResponse response,
                         AuthenticationException authException) throws IOException {

        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");

        ApiResponse<Void> body = ApiResponse.error(
                "Authentication required. Send a valid token in the Authorization header.");

        objectMapper.writeValue(response.getOutputStream(), body);
    }
}
