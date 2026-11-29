package com.salespro.crm.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

/**
 * Gives every request a trace id, logs one line per request, and returns
 * the id to the caller in the X-Request-Id header.
 *
 * Why it matters: when a user reports "I got an error", the generic 500
 * response is deliberately uninformative. The trace id is the thread
 * that ties their report to the exact stack trace in the server log,
 * without exposing anything internal to them.
 *
 * The id is accepted from an inbound X-Request-Id header when present so
 * a trace can be followed across the React app and this API, and
 * generated otherwise.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestTraceFilter extends OncePerRequestFilter {

    public static final String TRACE_ID = "traceId";
    public static final String HEADER = "X-Request-Id";

    /** Caller-supplied ids are truncated: they end up in every log line. */
    private static final int MAX_INBOUND_LENGTH = 64;

    private static final Logger log = LoggerFactory.getLogger(RequestTraceFilter.class);

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain)
            throws ServletException, IOException {

        String traceId = resolveTraceId(request);
        MDC.put(TRACE_ID, traceId);
        response.setHeader(HEADER, traceId);

        long startedAt = System.nanoTime();
        try {
            filterChain.doFilter(request, response);
        } finally {
            long millis = (System.nanoTime() - startedAt) / 1_000_000;

            // The query string is omitted on purpose: filters and search
            // terms can contain personal data such as email addresses.
            log.info("{} {} -> {} in {}ms",
                    request.getMethod(), request.getRequestURI(), response.getStatus(), millis);

            // Always cleared: the thread goes back to the pool and would
            // otherwise carry this id into an unrelated request.
            MDC.remove(TRACE_ID);
        }
    }

    private String resolveTraceId(HttpServletRequest request) {
        String inbound = request.getHeader(HEADER);
        if (StringUtils.hasText(inbound)) {
            String trimmed = inbound.trim();
            // Stripped to a safe character set so a hostile header cannot
            // inject newlines into the log and forge log entries.
            String safe = trimmed.replaceAll("[^A-Za-z0-9_.:-]", "");
            if (!safe.isEmpty()) {
                return safe.length() > MAX_INBOUND_LENGTH
                        ? safe.substring(0, MAX_INBOUND_LENGTH)
                        : safe;
            }
        }
        return UUID.randomUUID().toString().substring(0, 8);
    }
}
