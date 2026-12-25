package com.alico.gateway.auth;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * Enhanced JWT Token Service with Redis storage for scalable token management
 * and proper secret key handling.
 */
@Component
public class JwtTokenService {

    private final RedisTemplate<String, TokenRecord> redisTemplate;
    private final SecretKey secretKey;
    private final int tokenValidityHours;
    private final int defaultQuota;
    private final String issuer;
    private final String audience;

    public JwtTokenService(
            RedisTemplate<String, TokenRecord> redisTemplate,
            String secret,
            int tokenValidityHours,
            int defaultQuota,
            String issuer) {
        this(redisTemplate, secret, tokenValidityHours, defaultQuota, issuer, "loan-payment-api");
    }

    @Autowired
    public JwtTokenService(
            RedisTemplate<String, TokenRecord> redisTemplate,
            @Value("${security.jwt.secret}") String secret,
            @Value("${security.jwt.validity-hours:24}") int tokenValidityHours,
            @Value("${security.jwt.default-quota:100}") int defaultQuota,
            @Value("${security.jwt.issuer:BankAPI}") String issuer,
            @Value("${security.jwt.audience:loan-payment-api}") String audience) {
        this.redisTemplate = redisTemplate;
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("Required secret security.jwt.secret (JWT_SECRET) is missing or blank");
        }
        this.secretKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.tokenValidityHours = tokenValidityHours;
        this.defaultQuota = defaultQuota;
        this.issuer = issuer;
        this.audience = audience;
    }

    /**
     * Creates or retrieves an existing valid token for a user with default client ID.
     */
    public String getOrCreateToken(String sub, String[] roles) {
        return getOrCreateToken(sub, roles, "default");
    }

    /**
     * Creates or retrieves an existing valid token for a user
     */
    public String getOrCreateToken(String sub, String[] roles, String clientId) {
        String redisKey = "token:" + sub;

        // Check if we have a valid token in Redis
        TokenRecord record = redisTemplate.opsForValue().get(redisKey);
        if (record != null && Instant.ofEpochSecond(record.expiry).isAfter(Instant.now())) {
            return record.token;
        }

        // Otherwise, create new token
        return createToken(sub, roles, clientId);
    }

    /**
     * Creates a new JWT token and stores it in Redis
     */
    private String createToken(String sub, String[] roles, String clientId) {
        String tokenId = UUID.randomUUID().toString();
        Instant now = Instant.now();
        Instant exp = now.plus(tokenValidityHours, ChronoUnit.HOURS);

        String jwt = Jwts.builder()
                .setId(tokenId)
                .setSubject(sub)
                .setIssuer(issuer)
                .setAudience(audience)
                .claim("roles", roles)
                .claim("client_id", clientId)
                .claim("quota", defaultQuota)
                .setIssuedAt(Date.from(now))
                .setExpiration(Date.from(exp))
                .signWith(secretKey, SignatureAlgorithm.HS256)
                .compact();

        // Store in Redis with expiration
        TokenRecord record = new TokenRecord(jwt, exp.getEpochSecond(), defaultQuota);
        String redisKey = "token:" + sub;
        redisTemplate.opsForValue().set(redisKey, record);
        redisTemplate.expire(redisKey, tokenValidityHours, TimeUnit.HOURS);

        // Also store by token ID for revocation
        redisTemplate.opsForValue().set("jti:" + tokenId, record);
        redisTemplate.expire("jti:" + tokenId, tokenValidityHours, TimeUnit.HOURS);

        return jwt;
    }

    /**
     * Validates a token's signature and expiration
     */
    public boolean validateToken(String token) {
        try {
            Claims claims = parseToken(token);

            // Check if token is revoked (not in Redis)
            String tokenId = claims.getId();
            if (redisTemplate.opsForValue().get("jti:" + tokenId) == null) {
                return false;
            }

            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Decrease the token quota for rate limiting/usage tracking
     * @return true if quota was available and decreased, false if quota exhausted
     */
    public boolean decrementQuota(String token) {
        try {
            Claims claims = parseToken(token);
            String tokenId = claims.getId();
            String redisKey = "jti:" + tokenId;

            TokenRecord record = redisTemplate.opsForValue().get(redisKey);
            if (record == null || record.quota <= 0) {
                return false;
            }

            // Decrement quota
            record.quota -= 1;
            redisTemplate.opsForValue().set(redisKey, record);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Revoke a token - useful for logout or security breach
     */
    public void revokeToken(String token) {
        try {
            Claims claims = parseToken(token);
            String tokenId = claims.getId();
            String sub = claims.getSubject();

            // Remove from Redis
            redisTemplate.delete("jti:" + tokenId);
            redisTemplate.delete("token:" + sub);
        } catch (Exception ignored) {
            // Invalid token, nothing to revoke
        }
    }

    /**
     * Parse claims from token - used internally
     */
    private Claims parseToken(String token) {
        return Jwts.parserBuilder()
                .setSigningKey(secretKey)
                .requireIssuer(issuer)
                .requireAudience(audience)
                .build()
                .parseClaimsJws(token)
                .getBody();
    }

    /**
     * Get subject from token
     */
    public String getSub(String token) {
        return parseToken(token).getSubject();
    }

    /**
     * Get roles from token
     */
    @SuppressWarnings("unchecked")
    public String[] getRoles(String token) {
        List<String> roles = (List<String>) parseToken(token).get("roles", List.class);
        return roles.toArray(new String[0]);
    }

    /**
     * Get client ID from token
     */
    public String getClientId(String token) {
        return parseToken(token).get("client_id", String.class);
    }

    /**
     * Get remaining quota from token
     */
    public int getQuota(String token) {
        Claims claims = parseToken(token);
        String tokenId = claims.getId();
        TokenRecord record = redisTemplate.opsForValue().get("jti:" + tokenId);
        return record != null ? record.quota : 0;
    }

    /**
     * Record for token storage in Redis
     */
    @lombok.Data
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class TokenRecord {
        private String token;
        private long expiry;
        private int quota;
    }
}