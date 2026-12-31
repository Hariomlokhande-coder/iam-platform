package com.iamplatform.exception;

import com.iamplatform.common.CorrelationIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log =
            LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ErrorResponse> handleApi(
            ApiException ex,
            HttpServletRequest request) {

        ResponseEntity<ErrorResponse> response = build(
                ex.code(),
                ex.getMessage(),
                request,
                ex.details()
        );

        // A wait in the details also goes out as the standard header, which is what
        // the console reads to tell the user when to try again.
        if (ex.details().get("retryAfterSeconds") instanceof Number seconds) {
            return ResponseEntity
                    .status(response.getStatusCode())
                    .header(HttpHeaders.RETRY_AFTER, Long.toString(seconds.longValue()))
                    .body(response.getBody());
        }
        return response;
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleBeanValidation(
            MethodArgumentNotValidException ex,
            HttpServletRequest request) {

        Map<String, Object> fields = new LinkedHashMap<>();

        ex.getBindingResult().getFieldErrors()
                .forEach(e ->
                        fields.putIfAbsent(
                                e.getField(),
                                e.getDefaultMessage()
                        )
                );

        return build(
                ErrorCode.VALIDATION_FAILED,
                ErrorCode.VALIDATION_FAILED.defaultMessage(),
                request,
                fields
        );
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleUnreadableBody(HttpServletRequest request) {
        return build(ErrorCode.INVALID_REQUEST, "Request body is missing or invalid", request, Map.of());
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ErrorResponse> handleNotFound(
            NoResourceFoundException ex,
            HttpServletRequest request) {

        return build(
                ErrorCode.NOT_FOUND,
                ErrorCode.NOT_FOUND.defaultMessage(),
                request,
                Map.of()
        );
    }

    /**
     * A wrong method is the caller's mistake. Without this it fell through to the
     * catch-all and came back as a 500, with a stack trace in the error log.
     */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleMethodNotSupported(
            HttpRequestMethodNotSupportedException ex,
            HttpServletRequest request) {

        ResponseEntity<ErrorResponse> response = build(
                ErrorCode.METHOD_NOT_ALLOWED,
                ErrorCode.METHOD_NOT_ALLOWED.defaultMessage(),
                request,
                Map.of()
        );

        // A 405 must name the methods that would have worked (RFC 9110, section 15.5.6).
        Set<HttpMethod> supported = ex.getSupportedHttpMethods();
        if (supported == null || supported.isEmpty()) {
            return response;
        }
        return ResponseEntity
                .status(response.getStatusCode())
                .allow(supported.toArray(HttpMethod[]::new))
                .body(response.getBody());
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> handleAccessDenied(HttpServletRequest request) {
        return build(ErrorCode.FORBIDDEN, ErrorCode.FORBIDDEN.defaultMessage(), request, Map.of());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(
            Exception ex,
            HttpServletRequest request) {

        log.error("Unhandled exception", ex);

        return build(
                ErrorCode.INTERNAL_ERROR,
                ErrorCode.INTERNAL_ERROR.defaultMessage(),
                request,
                Map.of()
        );
    }

    private ResponseEntity<ErrorResponse> build(
            ErrorCode code,
            String message,
            HttpServletRequest request,
            Map<String, Object> details) {

        ErrorResponse body = ErrorResponse.of(
                code,
                message,
                request.getRequestURI(),
                CorrelationIdFilter.current(),
                details
        );

        return ResponseEntity
                .status(code.status())
                .body(body);
    }
}
