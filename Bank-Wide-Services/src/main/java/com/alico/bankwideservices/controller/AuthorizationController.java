package com.alico.bankwideservices.controller;

import com.alico.bankwideservices.dto.ApiResourceRegisterRequest;
import com.alico.bankwideservices.service.AuthorizationService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import io.swagger.v3.oas.annotations.tags.Tag;
@Tag(name = "Authorization", description = "Authorization management")
@RestController
@RequestMapping("/authorization/v1")
public class AuthorizationController {

    private final AuthorizationService authzService;

    public AuthorizationController(AuthorizationService authzService) {
        this.authzService = authzService;
    }

    // Only admin can call this
    @PostMapping("/api-resources")
    public ResponseEntity<?> registerApiResource(@RequestBody ApiResourceRegisterRequest request) {
        // in real scenario, we check if caller has role=admin
        authzService.registerApiResource(request);
        return ResponseEntity.ok("API resource registered");
    }
}