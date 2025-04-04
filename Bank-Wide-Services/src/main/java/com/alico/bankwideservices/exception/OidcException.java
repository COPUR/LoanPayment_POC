package com.alico.bankwideservices.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/**
 * Exception class for OIDC-related errors with standard OAuth2 error codes
 */
@Getter
public class OidcException extends RuntimeException {
    private final HttpStatus status;
    private final String errorCode;

    public OidcException(String message, HttpStatus status, String errorCode) {
        super(message);
        this.status = status;
        this.errorCode = errorCode;
    }

    // Common factory methods for typical OIDC errors
    public static OidcException invalidToken() {
        return new OidcException("Invalid token", HttpStatus.UNAUTHORIZED, "invalid_token");
    }

    public static OidcException expiredToken() {
        return new OidcException("Token has expired", HttpStatus.UNAUTHORIZED, "invalid_token");
    }

    public static OidcException invalidCredentials() {
        return new OidcException("Invalid username or password", HttpStatus.UNAUTHORIZED, "invalid_grant");
    }

    public static OidcException invalidGrant() {
        return new OidcException("Invalid grant", HttpStatus.BAD_REQUEST, "invalid_grant");
    }

    public static OidcException invalidScope(String scope) {
        return new OidcException("Invalid scope: " + scope, HttpStatus.BAD_REQUEST, "invalid_scope");
    }

    public static OidcException invalidClient() {
        return new OidcException("Invalid client", HttpStatus.UNAUTHORIZED, "invalid_client");
    }

    public static OidcException insufficientPermissions() {
        return new OidcException("Insufficient permissions", HttpStatus.FORBIDDEN, "insufficient_scope");
    }


    public static OidcException unregisteredDevice() {
        return new OidcException("Device is not registered with this account",
                HttpStatus.FORBIDDEN, "unregistered_device");
    }
    /**
     * Token has been revoked
     */
    public static OidcException revokedToken() {
        return new OidcException("Token has been revoked", HttpStatus.UNAUTHORIZED, "invalid_token");
    }

    /**
     * API quota exceeded
     */
    public static OidcException quotaExceeded() {
        return new OidcException("API quota exceeded. Please upgrade your plan.",
                HttpStatus.PAYMENT_REQUIRED, "quota_exceeded");
    }

    /**
     * Device mismatch in token request
     */
    public static OidcException deviceMismatch() {
        return new OidcException("Device ID does not match the one bound to this token",
                HttpStatus.FORBIDDEN, "device_mismatch");
    }

    /**
     * Rate limit exceeded
     */
    public static OidcException rateLimitExceeded() {
        return new OidcException("Rate limit exceeded. Try again later.",
                HttpStatus.TOO_MANY_REQUESTS, "rate_limit_exceeded");
    }

    /**
     * Account is locked
     */
    public static OidcException accountLocked() {
        return new OidcException("Account is temporarily locked due to too many failed login attempts",
                HttpStatus.FORBIDDEN, "account_locked");
    }

    /**
     * Account is disabled
     */
    public static OidcException accountDisabled() {
        return new OidcException("Account is disabled",
                HttpStatus.FORBIDDEN, "account_disabled");
    }

    /**
     * Missing parameter
     */
    public static OidcException missingParameter(String paramName) {
        return new OidcException("Required parameter missing: " + paramName,
                HttpStatus.BAD_REQUEST, "invalid_request");
    }

    /**
     * Unsupported client version
     */
    public static OidcException unsupportedClientVersion() {
        return new OidcException("Client version is not supported. Please update your application.",
                HttpStatus.UNPROCESSABLE_ENTITY, "unsupported_client_version");
    }
}