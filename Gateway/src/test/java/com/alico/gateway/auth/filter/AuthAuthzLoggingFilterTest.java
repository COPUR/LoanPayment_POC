package com.alico.gateway.auth.filter;

import com.alico.gateway.auth.JwtTokenService;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AuthAuthzLoggingFilterTest {

    @Test
    @SuppressWarnings("unchecked")
    void enforcesAuthOnProtectedRoutesAndAllowsOidcBypass() {
        JwtTokenService tokenService = mock(JwtTokenService.class);
        KafkaProducer<String, String> producer = mock(KafkaProducer.class);
        AuthAuthzLoggingFilter config = new AuthAuthzLoggingFilter(tokenService, producer, "gateway-audit");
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
        when(tokenService.validateToken("bad-tok")).thenReturn(false);
        filter.filter(invalidToken, chain).block();
        assertEquals(HttpStatus.UNAUTHORIZED, invalidToken.getResponse().getStatusCode());

        MockServerWebExchange validToken = MockServerWebExchange.from(
                MockServerHttpRequest.get("/loan/1").header("Authorization", "Bearer good-tok").build());
        when(tokenService.validateToken("good-tok")).thenReturn(true);
        when(tokenService.getSub("good-tok")).thenReturn("alice");
        when(tokenService.getRoles("good-tok")).thenReturn(new String[]{"USER"});
        filter.filter(validToken, chain).block();
        verify(producer).send(any(ProducerRecord.class));
    }

    @Test
    void worksWithoutKafkaProducer() {
        JwtTokenService tokenService = mock(JwtTokenService.class);
        when(tokenService.validateToken("tok")).thenReturn(true);
        when(tokenService.getSub("tok")).thenReturn("alice");
        when(tokenService.getRoles("tok")).thenReturn(new String[]{"USER"});

        AuthAuthzLoggingFilter config = new AuthAuthzLoggingFilter(tokenService, null, "gateway-audit");
        MockServerWebExchange valid = MockServerWebExchange.from(
                MockServerHttpRequest.get("/loan/2").header("Authorization", "Bearer tok").build());
        assertDoesNotThrow(() -> config.authzLoggingFilter().filter(valid, e -> Mono.empty()).block());
    }
}
