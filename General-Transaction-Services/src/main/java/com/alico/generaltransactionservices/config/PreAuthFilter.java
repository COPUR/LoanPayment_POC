package com.alico.generaltransactionservices.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Collections;

public class PreAuthFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        String userContext = request.getHeader("X-User-Context");

        if (userContext != null && !userContext.isEmpty()) {
            String role = "adminUser".equals(userContext) ? "ROLE_ADMIN" : "ROLE_USER";
            UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                    userContext, null, Collections.singletonList(new SimpleGrantedAuthority(role)));
            
            SecurityContextHolder.getContext().setAuthentication(auth);
        }

        filterChain.doFilter(request, response);
    }
}
