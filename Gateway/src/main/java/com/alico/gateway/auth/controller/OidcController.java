package com.alico.gateway.auth.controller;

import com.alico.gateway.auth.JwtTokenService;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/oidc")
public class OidcController {

    private final JwtTokenService tokenService;

    public OidcController(JwtTokenService tokenService) {
        this.tokenService = tokenService;
    }

    /**
     * POC: user logs in with sub & roles array. If a valid token exists, reuse it, else create new.
     */
    @PostMapping("/login")
    public String login(@RequestParam String sub,
                        @RequestParam(name = "roles", required = false) String[] roles) {
        if (roles == null) {
            roles = new String[]{"customer"}; // default
        }
        return tokenService.getOrCreateToken(sub, roles);
    }
}