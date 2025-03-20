package com.alico.bankwideservices.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public class AuthorizationException extends RuntimeException {
    private final HttpStatus status;

    public AuthorizationException(String message, HttpStatus status) {
        super(message);
        this.status = status;
    }

    public static AuthorizationException resourceAlreadyExists(String resourceName) {
        return new AuthorizationException("Resource already exists: " + resourceName, HttpStatus.CONFLICT);
    }

    public static AuthorizationException resourceNotFound(String resourceName) {
        return new AuthorizationException("Resource not found: " + resourceName, HttpStatus.NOT_FOUND);
    }

    public static AuthorizationException invalidPermission() {
        return new AuthorizationException("Invalid permission format", HttpStatus.BAD_REQUEST);
    }

    public static AuthorizationException adminPrivilegeRequired() {
        return new AuthorizationException("Admin privilege required", HttpStatus.FORBIDDEN);
    }
}