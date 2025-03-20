package com.alico.bankwideservices.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public class OidcException extends RuntimeException {
    private final HttpStatus status;

    public OidcException(String message, HttpStatus status) {
        super(message);
        this.status = status;
    }

    // Common factory methods for typical OIDC errors
    public static OidcException invalidToken() {
        return new OidcException("Invalid token", HttpStatus.UNAUTHORIZED);
    }

    public static OidcException expiredToken() {
        return new OidcException("Token has expired", HttpStatus.UNAUTHORIZED);
    }

    public static OidcException invalidGrant() {
        return new OidcException("Invalid grant", HttpStatus.BAD_REQUEST);
    }

    public static OidcException invalidScope(String scope) {
        return new OidcException("Invalid scope: " + scope, HttpStatus.BAD_REQUEST);
    }

    public static OidcException invalidClient() {
        return new OidcException("Invalid client", HttpStatus.UNAUTHORIZED);
    }

    public static OidcException insufficientPermissions() {
        return new OidcException("Insufficient permissions", HttpStatus.FORBIDDEN);
    }
}