package com.alico.bankwideservices.controller;

import com.alico.bankwideservices.dto.TokenResponseDto;
import com.alico.bankwideservices.service.AuthenticationManagementService;
import com.alico.bankwideservices.service.TokenManagementService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.NotBlank;

@RestController
@RequestMapping("/auth")
@Tag(name = "Authentication", description = "Authentication API")
@Validated
@RequiredArgsConstructor
public class AuthController {

    private final AuthenticationManagementService authService;
    private final TokenManagementService tokenService;

    @PostMapping("/v1/login")
    @Operation(
            summary = "Authenticate and get access token",
            description = "V1 login endpoint with enhanced security requirements and device binding"
    )
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Successfully authenticated"),
            @ApiResponse(responseCode = "400", description = "Missing required headers"),
            @ApiResponse(responseCode = "401", description = "Invalid credentials"),
            @ApiResponse(responseCode = "403", description = "Account disabled or locked"),
            @ApiResponse(responseCode = "422", description = "Unsupported client version")
    })
    public ResponseEntity<TokenResponseDto> loginV1(
            @RequestHeader("username") @NotBlank String username,
            @RequestHeader("password") @NotBlank String password,
            @RequestHeader("deviceId") @NotBlank String deviceId,
            @RequestHeader("deviceType") @NotBlank String deviceType,
            @RequestHeader(value="ipAddress", required=false) String ipAddress,
            @RequestHeader(value="clientVersion", required=false) String clientVersion,
            HttpServletRequest request) {

        String clientIp = ipAddress != null ? ipAddress : request.getRemoteAddr();

        TokenResponseDto tokenResponse = authService.authenticate(
                username, password, deviceId, deviceType, clientIp,
                clientVersion, request.getHeader("User-Agent"));

        return ResponseEntity.ok(tokenResponse);
    }

    /**
     * Token refresh endpoint
     */
    @PostMapping("/v1/refresh")
    @Operation(
            summary = "Refresh an access token",
            description = "Obtain a new access token using a refresh token"
    )
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Successfully refreshed token"),
            @ApiResponse(responseCode = "400", description = "Invalid refresh token"),
            @ApiResponse(responseCode = "401", description = "Invalid or expired token")
    })
    public ResponseEntity<TokenResponseDto> refreshToken(
            @RequestHeader("refreshToken") @NotBlank String refreshToken,
            @RequestHeader("deviceId") @NotBlank String deviceId,
            HttpServletRequest request) {

        TokenResponseDto tokenResponse = tokenService.refreshToken(
                refreshToken,
                deviceId,
                request.getRemoteAddr()
        );

        return ResponseEntity.ok(tokenResponse);
    }

    /**
     * Token revocation endpoint
     */
    @PostMapping("/v1/revoke")
    @Operation(
            summary = "Revoke a token",
            description = "Invalidate an access token or refresh token"
    )
    @ApiResponses(value = {
            @ApiResponse(responseCode = "204", description = "Token successfully revoked"),
            @ApiResponse(responseCode = "400", description = "Invalid token format")
    })
    public ResponseEntity<Void> revokeToken(
            @RequestHeader("token") @NotBlank String token) {

        tokenService.revokeToken(token);
        return ResponseEntity.noContent().build();
    }
}