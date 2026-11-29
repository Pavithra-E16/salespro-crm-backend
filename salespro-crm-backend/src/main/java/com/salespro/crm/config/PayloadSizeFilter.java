package com.salespro.crm.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.salespro.crm.dto.response.ApiResponse;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Rejects oversized request bodies before anything tries to parse them.
 *
 * Spring places no limit on the size of a JSON body, so without this a
 * single request carrying a very large payload would be read into memory
 * and parsed. CRM records are small; a megabyte is already generous.
 *
 * This relies on Content-Length, which ordinary clients always send. A
 * chunked request without it is not caught here and would need a limit
 * at the reverse proxy, which is where request limits belong in
 * production anyway.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
@RequiredArgsConstructor
public class PayloadSizeFilter extends OncePerRequestFilter {

    private static final long MAX_BODY_BYTES = 1024L * 1024L;

    private final ObjectMapper objectMapper;

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain)
            throws ServletException, IOException {

        long declared = request.getContentLengthLong();

        if (declared > MAX_BODY_BYTES) {
            response.setStatus(HttpStatus.PAYLOAD_TOO_LARGE.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding("UTF-8");

            objectMapper.writeValue(response.getOutputStream(), ApiResponse.error(
                    "Request body is too large. The maximum is "
                            + (MAX_BODY_BYTES / 1024) + " KB."));
            return;
        }

        filterChain.doFilter(request, response);
    }
}
