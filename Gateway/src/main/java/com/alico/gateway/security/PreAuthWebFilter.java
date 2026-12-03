package com.alico.gateway.security;

import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.util.Collections;

@Component
public class PreAuthWebFilter implements WebFilter {

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        HttpHeaders headers = exchange.getRequest().getHeaders();
        String userContext = headers.getFirst("X-User-Context");

        if (userContext != null && !userContext.isEmpty()) {
            // In a real scenario, this header would contain JSON with roles/username from Envoy
            // Here we assume it provides the authenticated username.
            UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                    userContext, null, Collections.singletonList(new SimpleGrantedAuthority("ROLE_USER")));
            
            return chain.filter(exchange)
                    .contextWrite(ReactiveSecurityContextHolder.withAuthentication(auth));
        }

        return chain.filter(exchange);
    }
}
