package com.alico.gateway.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class PreAuthWebFilterTest {

    @Test
    void setsAuthenticationWhenXUserContextPresentAndPassesThroughOtherwise() {
        PreAuthWebFilter filter = new PreAuthWebFilter();
        AtomicReference<Authentication> capturedAuth = new AtomicReference<>();

        WebFilterChain chain = exchange -> ReactiveSecurityContextHolder.getContext()
                .map(SecurityContext::getAuthentication)
                .doOnNext(capturedAuth::set)
                .then();

        MockServerWebExchange exchangeWithUser = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/loan/1").header("X-User-Context", "alice").build()
        );
        filter.filter(exchangeWithUser, chain).block();
        assertNotNull(capturedAuth.get());
        assertEquals("alice", capturedAuth.get().getName());
        assertTrue(capturedAuth.get().getAuthorities().stream()
                .anyMatch(a -> "ROLE_USER".equals(a.getAuthority())));

        capturedAuth.set(null);
        MockServerWebExchange exchangeWithoutUser = MockServerWebExchange.from(
                MockServerHttpRequest.get("/oidc/login").build()
        );
        filter.filter(exchangeWithoutUser, chain).block();
        assertNull(capturedAuth.get());
    }
}
