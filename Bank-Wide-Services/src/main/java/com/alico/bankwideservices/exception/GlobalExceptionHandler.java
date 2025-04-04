package com.alico.bankwideservices.exception;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.context.request.WebRequest;

import jakarta.validation.ConstraintViolationException;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@ControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger logger = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    // Authentication exceptions
    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<OAuthErrorResponse> handleBadCredentialsException(BadCredentialsException ex, WebRequest request) {
        logger.warn("Authentication failed: Bad credentials");

        return createOAuthErrorResponse(
                "invalid_grant",
                "Invalid credentials",
                HttpStatus.UNAUTHORIZED,
                request.getDescription(false));
    }

    @ExceptionHandler(UsernameNotFoundException.class)
    public ResponseEntity<OAuthErrorResponse> handleUsernameNotFoundException(UsernameNotFoundException ex, WebRequest request) {
        logger.warn("Authentication failed: {}", ex.getMessage());

        return createOAuthErrorResponse(
                "invalid_grant",
                "User not found",
                HttpStatus.UNAUTHORIZED,
                request.getDescription(false));
    }

    @ExceptionHandler(DisabledException.class)
    public ResponseEntity<OAuthErrorResponse> handleDisabledException(DisabledException ex, WebRequest request) {
        logger.warn("Authentication failed: Account disabled");

        return createOAuthErrorResponse(
                "account_disabled",
                "Account is disabled",
                HttpStatus.FORBIDDEN,
                request.getDescription(false));
    }

    @ExceptionHandler(LockedException.class)
    public ResponseEntity<OAuthErrorResponse> handleLockedException(LockedException ex, WebRequest request) {
        logger.warn("Authentication failed: Account locked");

        return createOAuthErrorResponse(
                "account_locked",
                "Account is locked",
                HttpStatus.FORBIDDEN,
                request.getDescription(false));
    }

    // OIDC exceptions
    @ExceptionHandler(OidcException.class)
    public ResponseEntity<OAuthErrorResponse> handleOidcException(OidcException ex, WebRequest request) {
        logger.warn("OIDC exception: {} ({})", ex.getMessage(), ex.getErrorCode());

        return createOAuthErrorResponse(
                ex.getErrorCode(),
                ex.getMessage(),
                ex.getStatus(),
                request.getDescription(false));
    }

    // Authorization exceptions
    @ExceptionHandler(AuthorizationException.class)
    public ResponseEntity<OAuthErrorResponse> handleAuthorizationException(AuthorizationException ex, WebRequest request) {
        logger.warn("Authorization exception: {}", ex.getMessage());

        return createOAuthErrorResponse(
                "insufficient_scope",
                ex.getMessage(),
                ex.getStatus(),
                request.getDescription(false));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<OAuthErrorResponse> handleAccessDeniedException(AccessDeniedException ex, WebRequest request) {
        logger.warn("Access denied: {}", ex.getMessage());

        return createOAuthErrorResponse(
                "insufficient_scope",
                "Access denied",
                HttpStatus.FORBIDDEN,
                request.getDescription(false));
    }

    // Validation exceptions
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<OAuthErrorResponse> handleValidationExceptions(MethodArgumentNotValidException ex, WebRequest request) {
        Map<String, String> errors = new HashMap<>();
        ex.getBindingResult().getAllErrors().forEach(error -> {
            String fieldName = ((FieldError) error).getField();
            String errorMessage = error.getDefaultMessage();
            errors.put(fieldName, errorMessage);
        });

        return createOAuthErrorResponse(
                "invalid_request",
                "Validation failed: " + errors,
                HttpStatus.BAD_REQUEST,
                request.getDescription(false));
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<OAuthErrorResponse> handleConstraintViolationException(ConstraintViolationException ex, WebRequest request) {
        logger.warn("Validation failed: {}", ex.getMessage());

        // Create structured validation errors
        Map<String, String> validationErrors = new HashMap<>();
        ex.getConstraintViolations().forEach(violation -> {
            String propertyPath = violation.getPropertyPath().toString();
            String message = violation.getMessage();
            validationErrors.put(propertyPath, message);
        });

        return createOAuthErrorResponse(
                "invalid_request",
                "Validation failed: " + validationErrors,
                HttpStatus.BAD_REQUEST,
                request.getDescription(false));
    }

    @ExceptionHandler(MissingRequestHeaderException.class)
    public ResponseEntity<OAuthErrorResponse> handleMissingRequestHeaderException(MissingRequestHeaderException ex, WebRequest request) {
        logger.warn("Missing required header: {}", ex.getHeaderName());

        return createOAuthErrorResponse(
                "invalid_request",
                "Required header '" + ex.getHeaderName() + "' is missing",
                HttpStatus.BAD_REQUEST,
                request.getDescription(false));
    }

    // Catch-all exception handler
    @ExceptionHandler(Exception.class)
    public ResponseEntity<OAuthErrorResponse> handleGlobalException(Exception ex, WebRequest request) {
        // Generate a unique error reference for tracking
        String errorReference = UUID.randomUUID().toString();

        logger.error("Unhandled exception occurred (ref: {})", errorReference, ex);

        return createOAuthErrorResponse(
                "server_error",
                "An unexpected error occurred (ref: " + errorReference + ")",
                HttpStatus.INTERNAL_SERVER_ERROR,
                request.getDescription(false).replaceAll("uri=.*", "uri=[REDACTED]"));
    }

    /**
     * Create an OAuth2-compliant error response
     */
    private ResponseEntity<OAuthErrorResponse> createOAuthErrorResponse(String error, String description, HttpStatus status, String path) {
        OAuthErrorResponse response = new OAuthErrorResponse(
                error,
                description,
                path,
                LocalDateTime.now()
        );

        return ResponseEntity
                .status(status)
                .header("X-Content-Type-Options", "nosniff")
                .header("Cache-Control", "no-store")
                .header("Pragma", "no-cache")
                .body(response);
    }

    /**
     * OAuth2-compliant error response class
     */
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class OAuthErrorResponse {
        private String error;
        private String error_description;
        private String path;
        private LocalDateTime timestamp;
    }
}