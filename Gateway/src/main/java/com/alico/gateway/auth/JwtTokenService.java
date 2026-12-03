package com.alico.gateway.auth;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/// 
/// POC: In-memory store for user tokens.
///  
@Component
public class JwtTokenService {

    private static final String SECRET_KEY = "ORANGES_ARE_STRONG_SECRET";
    private static final long TOKEN_VALIDITY_DAYS = 7;

    // In-memory store: sub -> (token, expiry)
    private final Map<String, TokenRecord> tokenStore = new ConcurrentHashMap<>();

    public String getOrCreateToken(String sub, String[] roles) {
        // 1) Check existing
        TokenRecord record = tokenStore.get(sub);
        if (record != null && record.expiry > Instant.now().getEpochSecond()) {
            // still valid
            return record.token;
        }
        // otherwise, create new
        return createToken(sub, roles);
    }

    private String createToken(String sub, String[] roles) {
        Instant now = Instant.now();
        Instant exp = now.plus(TOKEN_VALIDITY_DAYS, ChronoUnit.DAYS);

        String jwt = Jwts.builder()
                .setSubject(sub)
                .claim("roles", roles)
                .setIssuedAt(Date.from(now))
                .setExpiration(Date.from(exp))
                .signWith(SignatureAlgorithm.HS256, SECRET_KEY)
                .compact();

        tokenStore.put(sub, new TokenRecord(jwt, exp.getEpochSecond()));
        return jwt;
    }

    public boolean validateToken(String token) {
        try {
            Jwts.parser()
                    .setSigningKey(SECRET_KEY)
                    .parseClaimsJws(token);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public String getSub(String token) {
        return Jwts.parser()
                .setSigningKey(SECRET_KEY)
                .parseClaimsJws(token)
                .getBody()
                .getSubject();
    }

    public String[] getRoles(String token) {
        List<String> roles = (List<String>) Jwts.parser()
                .setSigningKey(SECRET_KEY)
                .parseClaimsJws(token)
                .getBody()
                .get("roles", List.class);
        return roles.toArray(new String[0]);
    }

    private static class TokenRecord {
        String token;
        long expiry;

        public TokenRecord(String token, long expiry) {
            this.token = token;
            this.expiry = expiry;
        }
    }
}