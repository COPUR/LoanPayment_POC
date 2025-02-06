package com.alico.gateway.auth.service;

import com.alico.gateway.auth.client.*;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
public class GatewayAuthManager {

    private final JWTAuthServiceClient authClient;

    public GatewayAuthManager(JWTAuthServiceClient authClient) {
        this.authClient = authClient;
    }

    /**
     * A method to register a new user from the Gateway side.
     */
    public Mono<RegisterResponse> registerNewUser(RegisterRequest req) {
        return authClient.registerUser(req)
            .doOnNext(resp -> {
                // e.g. log success, or do something with resp
            });
    }

    /**
     * A method to login user from Gateway side,
     * returns the JWT token if success.
     */
    public Mono<TokenResponse> loginUser(LoginRequest req) {
        return authClient.login(req)
            .doOnNext(tokenResp -> {
                // e.g. store token somewhere
            });
    }
}