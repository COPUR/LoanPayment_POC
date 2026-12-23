package com.alico.gateway.auth.filter;

import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AuthAuthzLoggingFilterTest {

    @Test
    @SuppressWarnings("unchecked")
    void enforcesAuthOnProtectedRoutesAndAllowsOidcBypass() {
        ReactiveJwtDecoder decoder = mock(ReactiveJwtDecoder.class);
        KafkaProducer<String, String> producer = mock(KafkaProducer.class);
        AuthAuthzLoggingFilter config = new AuthAuthzLoggingFilter(decoder, producer, "gateway-audit");
        WebFilter filter = config.authzLoggingFilter();
        WebFilterChain chain = exchange -> Mono.empty();

        MockServerWebExchange oidc = MockServerWebExchange.from(MockServerHttpRequest.get("/oidc/token").build());
        filter.filter(oidc, chain).block();
        assertNull(oidc.getResponse().getStatusCode());

        MockServerWebExchange missingAuth = MockServerWebExchange.from(MockServerHttpRequest.get("/loan/1").build());
        filter.filter(missingAuth, chain).block();
        assertEquals(HttpStatus.UNAUTHORIZED, missingAuth.getResponse().getStatusCode());

        MockServerWebExchange invalidToken = MockServerWebExchange.from(
                MockServerHttpRequest.get("/loan/1").header("Authorization", "Bearer bad-tok").build());
        when(decoder.decode("bad-tok")).thenReturn(Mono.error(new JwtException("invalid")));
        filter.filter(invalidToken, chain).block();
        assertEquals(HttpStatus.UNAUTHORIZED, invalidToken.getResponse().getStatusCode());

        Jwt validJwt = Jwt.withTokenValue("good-tok")
                .header("alg", "RS256")
                .subject("alice")
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(60))
                .claim("realm_access", Map.of("roles", List.of("CUSTOMER")))
                .build();
        MockServerWebExchange validToken = MockServerWebExchange.from(
                MockServerHttpRequest.get("/loan/1").header("Authorization", "Bearer good-tok").build());
        when(decoder.decode("good-tok")).thenReturn(Mono.just(validJwt));
        filter.filter(validToken, chain).block();
        verify(producer).send(any(ProducerRecord.class));
    }

    @Test
    void worksWithoutKafkaProducer() {
        ReactiveJwtDecoder decoder = mock(ReactiveJwtDecoder.class);
        Jwt validJwt = Jwt.withTokenValue("tok")
                .header("alg", "RS256")
                .subject("alice")
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(60))
                .claim("roles", List.of("CUSTOMER"))
                .build();
        when(decoder.decode("tok")).thenReturn(Mono.just(validJwt));

        AuthAuthzLoggingFilter config = new AuthAuthzLoggingFilter(decoder, null, "gateway-audit");
        MockServerWebExchange valid = MockServerWebExchange.from(
                MockServerHttpRequest.get("/loan/2").header("Authorization", "Bearer tok").build());
        assertDoesNotThrow(() -> config.authzLoggingFilter().filter(valid, e -> Mono.empty()).block());
    }
}
