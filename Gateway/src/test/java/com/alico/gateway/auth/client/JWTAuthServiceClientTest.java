package com.alico.gateway.auth.client;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class JWTAuthServiceClientTest {

    private HttpServer server;
    private JWTAuthServiceClient client;

    @BeforeEach
    void setUp() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/auth/register", exchange -> {
            byte[] reqBody = exchange.getRequestBody().readAllBytes();
            String body = new String(reqBody, StandardCharsets.UTF_8);
            if (body.contains("dup-user")) {
                byte[] err = "{\"error\":\"duplicate\"}".getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(409, err.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(err);
                }
                return;
            }
            byte[] ok = "{\"userId\":7,\"message\":\"created\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, ok.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(ok);
            }
        });
        server.createContext("/auth/login", exchange -> {
            byte[] reqBody = exchange.getRequestBody().readAllBytes();
            String body = new String(reqBody, StandardCharsets.UTF_8);
            if (body.contains("bad-pass")) {
                byte[] err = "{\"error\":\"unauthorized\"}".getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(401, err.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(err);
                }
                return;
            }
            byte[] ok = "{\"token\":\"mock-jwt-value\",\"tokenType\":\"Bearer\",\"expiresIn\":3600}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, ok.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(ok);
            }
        });
        server.start();
        client = new JWTAuthServiceClient("http://127.0.0.1:" + server.getAddress().getPort());
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    @Test
    void registerUserAndLoginSuccessAndErrorBranches() {
        RegisterRequest okReg = new RegisterRequest();
        okReg.setUsername("alice");
        okReg.setPassword("secret");
        okReg.setEmail("alice@example.com");
        RegisterResponse regResp = client.registerUser(okReg).block();
        assertNotNull(regResp);
        assertEquals(7L, regResp.getUserId());

        RegisterRequest dupReg = new RegisterRequest();
        dupReg.setUsername("dup-user");
        assertThrows(WebClientResponseException.class, () -> client.registerUser(dupReg).block());

        LoginRequest okLogin = new LoginRequest();
        okLogin.setUsername("alice");
        okLogin.setPassword("secret");
        TokenResponse tokResp = client.login(okLogin).block();
        assertNotNull(tokResp);
        assertEquals("Bearer", tokResp.getTokenType());

        LoginRequest badLogin = new LoginRequest();
        badLogin.setUsername("alice");
        badLogin.setPassword("bad-pass");
        assertThrows(WebClientResponseException.class, () -> client.login(badLogin).block());
    }
}
