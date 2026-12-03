package com.alico.gateway;

import com.alico.gateway.auth.client.LoginRequest;
import com.alico.gateway.auth.client.TokenResponse;


import com.alico.gateway.auth.client.JWTAuthServiceClient;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.*;
import reactor.core.publisher.Mono;

@Component
public class AuthWebFilter implements WebFilter {

    private final JWTAuthServiceClient authClient;

    public AuthWebFilter(JWTAuthServiceClient authClient) {
        this.authClient = authClient;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {

        // 1. Suppose X-Username and X-Password are in HTTP headers
        String username = exchange.getRequest()
                .getHeaders()
                .getFirst("X-Username");
        String password = exchange.getRequest()
                .getHeaders()
                .getFirst("X-Password");

        // If no credentials, let's proceed or block
        if (username == null || password == null) {
            // We can either skip or block. Let's skip for demonstration:
            return chain.filter(exchange);
        }

        // 2. Build a request DTO
        LoginRequest loginReq = new LoginRequest();
        loginReq.setUsername(username);
        loginReq.setPassword(password);

        // 3. Call the authClient to do a login
        return authClient.login(loginReq)
                .flatMap((TokenResponse tokenResp) -> {
                    // 3a. If success, do something with tokenResp (like store in exchange)
                    exchange.getAttributes().put("X-User-Token", tokenResp.getToken());
                    // Then proceed
                    return chain.filter(exchange);
                })
                .onErrorResume(err -> {
                    // If the login call fails or returns error
                    exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
                    return exchange.getResponse().setComplete();
                });
    }
}