package com.alico.bankwideservices.controller;

import com.alico.bankwideservices.dto.ApiResourceRegisterRequest;
import com.alico.bankwideservices.exception.AuthorizationException;
import com.alico.bankwideservices.service.AuthorizationService;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import jakarta.validation.Valid;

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
    public ResponseEntity<?> registerApiResource(@Valid @RequestBody ApiResourceRegisterRequest request) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"))) {
            throw AuthorizationException.adminPrivilegeRequired();
        }

        authzService.registerApiResource(request);
        return ResponseEntity.ok("API resource registered");
    }
}