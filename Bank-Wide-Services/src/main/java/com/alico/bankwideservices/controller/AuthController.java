package com.alico.bankwideservices.controller;

import com.alico.bankwideservices.dto.TokenResponseDto;
import com.alico.bankwideservices.exception.GlobalExceptionHandler.OAuthErrorResponse;
import com.alico.bankwideservices.service.AuthenticationManagementService;
import com.alico.bankwideservices.service.TokenManagementService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.NotBlank;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;

/**
 * Retired Bank-Wide token issuance controller (ADR-029 Decision 6).
 * OAuth 2.1 tokens, refresh, and revocation are delegated to Keycloak.
 */
@RestController
@RequestMapping("/auth")
@Tag(name = "Authentication (Retired)", description = "Token issuance retired in favor of Keycloak OAuth 2.1")
@Validated
public class AuthController {

    private final AuthenticationManagementService authService;
    private final TokenManagementService tokenService;
    private final String issuerUri;

    public AuthController(
            AuthenticationManagementService authService,
            TokenManagementService tokenService,
            @Value("${spring.security.oauth2.resourceserver.jwt.issuer-uri:http://localhost:8091/realms/loanpayment}") String issuerUri) {
        this.authService = authService;
        this.tokenService = tokenService;
        this.issuerUri = issuerUri;
    }

    @PostMapping("/v1/login")
    @Operation(summary = "Retired: use Keycloak OAuth 2.1 token endpoint")
    public ResponseEntity<OAuthErrorResponse> loginV1(
            @RequestHeader(value = "username", required = false) String username,
            @RequestHeader(value = "password", required = false) String password,
            @RequestHeader(value = "deviceId", required = false) String deviceId,
            @RequestHeader(value = "deviceType", required = false) String deviceType,
            @RequestHeader(value = "ipAddress", required = false) String ipAddress,
            @RequestHeader(value = "clientVersion", required = false) String clientVersion,
            HttpServletRequest request) {
        return retiredResponse(request.getRequestURI(),
                "Bank-Wide token issuance is retired; obtain OAuth 2.1 tokens from Keycloak (" + issuerUri + ").");
    }

    @PostMapping("/v1/refresh")
    @Operation(summary = "Retired: use Keycloak OAuth 2.1 refresh token endpoint")
    public ResponseEntity<OAuthErrorResponse> refreshToken(
            @RequestHeader(value = "refreshToken", required = false) String refreshToken,
            @RequestHeader(value = "deviceId", required = false) String deviceId,
            HttpServletRequest request) {
        return retiredResponse(request.getRequestURI(),
                "Bank-Wide token refresh is retired; use Keycloak OAuth 2.1 token endpoint with grant_type=refresh_token.");
    }

    @PostMapping("/v1/revoke")
    @Operation(summary = "Retired: use Keycloak OAuth 2.1 revocation endpoint")
    public ResponseEntity<OAuthErrorResponse> revokeToken(
            @RequestHeader("token") @NotBlank String token,
            HttpServletRequest request) {
        return retiredResponse(request.getRequestURI(),
                "Bank-Wide token revocation is retired; use Keycloak OAuth 2.1 revocation endpoint.");
    }

    private ResponseEntity<OAuthErrorResponse> retiredResponse(String path, String description) {
        return ResponseEntity.status(HttpStatus.GONE)
                .header("Cache-Control", "no-store")
                .header("X-Content-Type-Options", "nosniff")
                .body(new OAuthErrorResponse("token_issuance_retired", description, path, LocalDateTime.now()));
    }
}
