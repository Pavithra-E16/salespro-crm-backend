package com.salespro.crm.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/**
 * The single response envelope used by every endpoint, so the React
 * frontend can rely on one predictable shape.
 *
 * Success: { "success": true,  "message": "...", "data": { ... } }
 * Failure: { "success": false, "message": "...", "errors": [ ... ] }
 *
 * Null fields are omitted, so a success response carries no "errors"
 * key, a failure response carries no "data" key, and traceId appears
 * only where it is useful.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiResponse<T>(
        boolean success,
        String message,
        T data,
        List<String> errors,

        /**
         * Present only on unexpected server errors. The client can quote
         * it when reporting a problem, and it matches the trace id on the
         * logged stack trace, so support can find the exact failure
         * without the response having to reveal anything internal.
         */
        String traceId
) {

    public static <T> ApiResponse<T> ok(String message, T data) {
        return new ApiResponse<>(true, message, data, null, null);
    }

    public static <T> ApiResponse<T> ok(String message) {
        return new ApiResponse<>(true, message, null, null, null);
    }

    public static <T> ApiResponse<T> error(String message, List<String> errors) {
        return new ApiResponse<>(false, message, null, errors == null ? List.of() : errors, null);
    }

    public static <T> ApiResponse<T> error(String message) {
        return error(message, List.of());
    }

    /** For a 500, where the caller needs something to quote back to support. */
    public static <T> ApiResponse<T> errorWithTrace(String message, String traceId) {
        return new ApiResponse<>(false, message, null, List.of(), traceId);
    }
}
