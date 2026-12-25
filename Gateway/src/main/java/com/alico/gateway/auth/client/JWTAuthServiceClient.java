package com.alico.gateway.auth.client;

import io.netty.channel.ChannelOption;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Mono;
import reactor.netty.http.client.HttpClient;

import java.time.Duration;

/**
 * A client that talks to the "AuthController"
 * in the BankWideCommonServices microservice,
 * handling user creation (register) and login (auth).
 */
@Service
@Slf4j
public class JWTAuthServiceClient {

    private final WebClient webClient;

    public JWTAuthServiceClient(String authBaseUrl) {
        this(authBaseUrl, 3000, 5000);
    }

    @Autowired
    public JWTAuthServiceClient(
            @Value("${bankwidecommonservices.auth.url:}") String authBaseUrl,
            @Value("${gateway.http.connect-timeout-ms:3000}") int connectTimeoutMs,
            @Value("${gateway.http.read-timeout-ms:5000}") int readTimeoutMs) {
        HttpClient httpClient = HttpClient.create()
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, connectTimeoutMs)
                .responseTimeout(Duration.ofMillis(readTimeoutMs));
        this.webClient = WebClient.builder()
                .baseUrl(authBaseUrl)
                .clientConnector(new ReactorClientHttpConnector(httpClient))
                .build();
    }

    /**
     * Register (create) a new user.
     *
     * @param request user data (username, password, email, roles, etc.)
     * @return a Mono of RegisterResponse (could contain userId, success msg, etc.)
     */
    public Mono<RegisterResponse> registerUser(RegisterRequest request) {
        return webClient.post()
                .uri("/auth/register")
                .bodyValue(request)
                .retrieve()
                .bodyToMono(RegisterResponse.class)
                .onErrorResume(WebClientResponseException.class, ex -> {
                    log.error("Error during user registration: {}", ex.getResponseBodyAsString());
                    return Mono.error(ex);
                });
    }

    /**
     * Login a user, returning a JWT on success.
     *
     * @param request includes username/password
     * @return a Mono<TokenResponse> with the JWT token or error
     */
    public Mono<TokenResponse> login(LoginRequest request) {
        return webClient.post()
                .uri("/auth/login")
                .bodyValue(request)
                .retrieve()
                .bodyToMono(TokenResponse.class)
                .onErrorResume(WebClientResponseException.class, ex -> {
                    log.error("Login error: {}", ex.getResponseBodyAsString());
                    return Mono.error(ex);
                });
    }

    // extend methods if needed:
    // - revokeToken(token) if possible
    // - killSwitch()
    // - fetchUserProfile(userId)
    // etc.
}