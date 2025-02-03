package com.alico.bankwideservices.controller;

import com.alico.bankwideservices.service.AuthenticationManagementService;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/auth")
public class AuthController {

    private final AuthenticationManagementService authService;

    public AuthController(AuthenticationManagementService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    public String login(@RequestHeader("username") String username,
                        @RequestHeader("password") String password,
                        @RequestHeader(value="deviceId", required=false) String deviceId,
                        @RequestHeader(value="deviceType", required=false) String deviceType,
                        @RequestHeader(value="ipAddress", required=false) String ipAddress) {
        // returns JWT
        return authService.authenticate(username, password, deviceId, deviceType, ipAddress);
    }
}