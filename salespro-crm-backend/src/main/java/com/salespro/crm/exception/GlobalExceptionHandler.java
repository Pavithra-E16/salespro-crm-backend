package com.salespro.crm.exception;

import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import com.salespro.crm.config.RequestTraceFilter;
import com.salespro.crm.dto.response.ApiResponse;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.data.mapping.PropertyReferenceException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Catches exceptions thrown anywhere in the controller layer and turns
 * them into the standard {@link ApiResponse} error shape with a correct
 * HTTP status code.
 *
 * Why this class matters: without it, Spring returns its own error JSON
 * (and in some configurations a stack trace), which would leak internal
 * details and give the React frontend an inconsistent response shape.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /** Matches Hibernate's "Could not resolve attribute 'xyz' of '...'" message. */
    private static final Pattern UNRESOLVED_ATTRIBUTE =
            Pattern.compile("(?i)could not resolve attribute '([^']+)'");

    /** 404 - the record does not exist. */
    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ApiResponse<Void>> handleNotFound(ResourceNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ApiResponse.error(ex.getMessage()));
    }

    /** 409 - uniqueness rule broken, e.g. duplicate email. */
    @ExceptionHandler(DuplicateResourceException.class)
    public ResponseEntity<ApiResponse<Void>> handleDuplicate(DuplicateResourceException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ApiResponse.error(ex.getMessage()));
    }

    /** 409 - a CRM business rule rejected the request. */
    @ExceptionHandler(BusinessRuleException.class)
    public ResponseEntity<ApiResponse<Void>> handleBusinessRule(BusinessRuleException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ApiResponse.error(ex.getMessage()));
    }

    /**
     * 400 - @Valid failed on a request body. Each invalid field is
     * reported as "fieldName: what went wrong".
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Void>> handleValidation(MethodArgumentNotValidException ex) {
        List<String> errors = ex.getBindingResult().getAllErrors().stream()
                .map(error -> error instanceof FieldError fe
                        ? fe.getField() + ": " + fe.getDefaultMessage()
                        : error.getDefaultMessage())
                .sorted()
                .toList();
        return ResponseEntity.badRequest()
                .body(ApiResponse.error("Validation failed", errors));
    }

    /** 400 - @Validated failed on a path variable or query parameter. */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiResponse<Void>> handleConstraintViolation(ConstraintViolationException ex) {
        List<String> errors = ex.getConstraintViolations().stream()
                .map(v -> v.getPropertyPath() + ": " + v.getMessage())
                .sorted()
                .toList();
        return ResponseEntity.badRequest()
                .body(ApiResponse.error("Validation failed", errors));
    }

    /**
     * 400 - malformed JSON, or a value that cannot be converted, such as
     * role "MANAGER" when only ADMIN and SALES exist.
     *
     * The message is rebuilt by hand because Jackson's own message
     * contains package names and parser internals that must not be sent
     * to a client.
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse<Void>> handleUnreadable(HttpMessageNotReadableException ex) {
        if (ex.getCause() instanceof InvalidFormatException ife) {
            String field = fieldPath(ife);
            Class<?> target = ife.getTargetType();

            String detail = target != null && target.isEnum()
                    ? field + ": must be one of " + Arrays.toString(target.getEnumConstants())
                    : field + ": '" + ife.getValue() + "' is not a valid value";

            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Validation failed", List.of(detail)));
        }

        // Anything else here is broken JSON syntax.
        return ResponseEntity.badRequest()
                .body(ApiResponse.error("Request body is missing or not valid JSON"));
    }

    /** 400 - a path variable or query parameter had the wrong type. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResponse<Void>> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        Class<?> required = ex.getRequiredType();
        String detail = required != null && required.isEnum()
                ? ex.getName() + ": must be one of " + Arrays.toString(required.getEnumConstants())
                : ex.getName() + ": '" + ex.getValue() + "' is not a valid value";
        return ResponseEntity.badRequest()
                .body(ApiResponse.error("Invalid request parameter", List.of(detail)));
    }

    /**
     * 400 - ?sort= named a field that does not exist on the entity.
     * Thrown by Spring Data for derived (findBy...) queries.
     */
    @ExceptionHandler(PropertyReferenceException.class)
    public ResponseEntity<ApiResponse<Void>> handleBadSortProperty(PropertyReferenceException ex) {
        return unknownField(ex.getPropertyName());
    }

    /**
     * 400 - the same mistake, but on a repository method annotated with
     * @Query.
     *
     * For a JPQL query Spring Data appends "order by l.&lt;field&gt;"
     * straight into the statement instead of validating the property, so
     * Hibernate raises UnknownPathException wrapped in this exception
     * rather than a PropertyReferenceException. Without this handler a
     * simple ?sort= typo would surface as a 500.
     *
     * Anything else wrapped in this exception is a genuine server fault,
     * so it is logged and reported as 500. The Hibernate message is never
     * returned to the client because it contains the entity class name
     * and the full JPQL statement.
     */
    @ExceptionHandler(InvalidDataAccessApiUsageException.class)
    public ResponseEntity<ApiResponse<Void>> handleInvalidDataAccessUsage(
            InvalidDataAccessApiUsageException ex) {

        Matcher matcher = UNRESOLVED_ATTRIBUTE.matcher(String.valueOf(rootMessage(ex)));
        if (matcher.find()) {
            return unknownField(matcher.group(1));
        }

        log.error("Invalid data access usage", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ApiResponse.error("An unexpected error occurred. Please contact support."));
    }

    private ResponseEntity<ApiResponse<Void>> unknownField(String field) {
        return ResponseEntity.badRequest()
                .body(ApiResponse.error("Invalid sort or filter field",
                        List.of("Unknown field '" + field + "'")));
    }

    /** 400 - a required query parameter was missing. */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiResponse<Void>> handleMissingParam(MissingServletRequestParameterException ex) {
        return ResponseEntity.badRequest()
                .body(ApiResponse.error("Missing required parameter '" + ex.getParameterName() + "'"));
    }

    /** 429 - too many failed logins from this client. */
    @ExceptionHandler(TooManyAttemptsException.class)
    public ResponseEntity<ApiResponse<Void>> handleTooManyAttempts(TooManyAttemptsException ex) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .body(ApiResponse.error(ex.getMessage()));
    }

    /**
     * 409 - the database rejected the write: a unique index, a foreign key,
     * or a CHECK constraint such as chk_opportunity_amount_positive.
     * This is the safety net behind our service-level checks.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiResponse<Void>> handleDataIntegrity(DataIntegrityViolationException ex) {
        log.warn("Database constraint violated: {}", rootMessage(ex));
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ApiResponse.error("The request conflicts with existing data or a database rule"));
    }

    /**
     * 404 - the URL matches no endpoint.
     *
     * Both exceptions are needed: Spring MVC raises NoResourceFoundException
     * for an unmatched path and NoHandlerFoundException only when
     * throw-exception-if-no-handler-found is enabled.
     */
    @ExceptionHandler({NoResourceFoundException.class, NoHandlerFoundException.class})
    public ResponseEntity<ApiResponse<Void>> handleNoEndpoint(Exception ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ApiResponse.error("The requested endpoint does not exist"));
    }

    /** 405 - right URL, wrong HTTP method (e.g. DELETE on /api/users). */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiResponse<Void>> handleMethodNotAllowed(HttpRequestMethodNotSupportedException ex) {
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
                .body(ApiResponse.error("HTTP method " + ex.getMethod() + " is not supported by this endpoint"));
    }

    /** 415 - body sent without (or with the wrong) Content-Type. */
    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ApiResponse<Void>> handleUnsupportedMediaType(HttpMediaTypeNotSupportedException ex) {
        return ResponseEntity.status(HttpStatus.UNSUPPORTED_MEDIA_TYPE)
                .body(ApiResponse.error("Content-Type must be application/json"));
    }

    /**
     * 403 - the account exists and the password is correct, but the
     * account has been deactivated (users.active = 0).
     *
     * Declared before the general AuthenticationException handler
     * because DisabledException is a subclass of it and the most
     * specific handler wins.
     */
    @ExceptionHandler(DisabledException.class)
    public ResponseEntity<ApiResponse<Void>> handleDisabled(DisabledException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(ApiResponse.error("This account has been deactivated. Contact an administrator."));
    }

    /**
     * 401 - login failed. Wrong password and unknown email deliberately
     * produce the same message so the API cannot be used to discover
     * which email addresses are registered.
     */
    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ApiResponse<Void>> handleAuthentication(AuthenticationException ex) {
        log.debug("Authentication failed: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(ApiResponse.error("Invalid email or password"));
    }

    /**
     * 403 - authenticated but not permitted, raised by @PreAuthorize.
     *
     * This handler is required, not optional: without it the catch-all
     * below would turn every authorization failure into a 500.
     */
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiResponse<Void>> handleAccessDenied(AccessDeniedException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(ApiResponse.error("You do not have permission to perform this action."));
    }

    /**
     * 500 - anything we did not anticipate. The real cause is written to
     * the server log; the client gets a generic message so we never leak
     * a stack trace or internal class names.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleUnexpected(Exception ex) {
        log.error("Unhandled exception", ex);

        // The response stays deliberately vague, but carries the trace id
        // so the caller can quote it and support can find this exact
        // stack trace in the log.
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ApiResponse.errorWithTrace(
                        "An unexpected error occurred. Please contact support.",
                        MDC.get(RequestTraceFilter.TRACE_ID)));
    }

    /** Builds "role" or "customer.id" from Jackson's reference chain. */
    private String fieldPath(InvalidFormatException ife) {
        String path = ife.getPath().stream()
                .map(InvalidFormatException.Reference::getFieldName)
                .filter(Objects::nonNull)
                .collect(Collectors.joining("."));
        return path.isEmpty() ? "request body" : path;
    }

    /** Walks to the deepest cause so log lines point at the real problem. */
    private String rootMessage(Throwable ex) {
        Throwable root = ex;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        return root.getMessage() == null ? ex.getClass().getSimpleName() : root.getMessage();
    }
}
