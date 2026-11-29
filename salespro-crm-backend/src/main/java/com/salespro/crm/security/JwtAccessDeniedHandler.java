package com.salespro.crm.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.salespro.crm.dto.response.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * Returns 403 when the caller is authenticated but lacks the required
 * role, for example a SALES user calling an ADMIN-only endpoint.
 *
 * The distinction matters to the frontend: 401 means "log in again",
 * 403 means "you are logged in but not allowed here".
 */
@Component
@RequiredArgsConstructor
public class JwtAccessDeniedHandler implements AccessDeniedHandler {

    private final ObjectMapper objectMapper;

    @Override
    public void handle(HttpServletRequest request,
                       HttpServletResponse response,
                       AccessDeniedException accessDeniedException) throws IOException {

        response.setStatus(HttpStatus.FORBIDDEN.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");

        ApiResponse<Void> body = ApiResponse.error(
                "You do not have permission to perform this action.");

        objectMapper.writeValue(response.getOutputStream(), body);
    }
}
