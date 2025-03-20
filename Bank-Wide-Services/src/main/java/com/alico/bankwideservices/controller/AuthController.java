package com.alico.bankwideservices.controller;

import com.alico.bankwideservices.exception.OidcException;
import com.alico.bankwideservices.service.AuthenticationManagementService;
import lombok.Getter;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import jakarta.validation.constraints.NotBlank;

@RestController
@RequestMapping("/auth")
public class AuthController {

    private final AuthenticationManagementService authService;

    public AuthController(AuthenticationManagementService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    public ResponseEntity<TokenResponse> login(
            @RequestHeader("username") @NotBlank String username,
            @RequestHeader("password") @NotBlank String password,
            @RequestHeader(value="deviceId", required=false) String deviceId,
            @RequestHeader(value="deviceType", required=false) String deviceType,
            @RequestHeader(value="ipAddress", required=false) String ipAddress) {

        String token = authService.authenticate(username, password, deviceId, deviceType, ipAddress);
        return ResponseEntity.ok(new TokenResponse(token));
    }

    @Getter
    private static class TokenResponse {
        private final String accessToken;
        private final String tokenType = "Bearer";

        public TokenResponse(String accessToken) {
            this.accessToken = accessToken;
        }
    }
}