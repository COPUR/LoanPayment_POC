package com.alico.bankwideservices.service;

import com.alico.bankwideservices.config.OidcProperties;
import com.alico.bankwideservices.dto.TokenResponseDto;
import com.alico.bankwideservices.entity.oidc.OidcClientEntity;
import com.alico.bankwideservices.entity.oidc.OidcTokenEntity;
import com.alico.bankwideservices.entity.oidc.UserEntity;
import com.alico.bankwideservices.exception.OidcException;
import com.alico.bankwideservices.repository.OidcTokenRepository;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.SecretKey;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Unified service for token management that combines OIDC and API security capabilities
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class TokenManagementService {
    private final OidcTokenRepository tokenRepository;
    private final OidcProperties oidcProperties;
    private final SecretKey jwtSigningKey;
    private final PasswordEncoder passwordEncoder;
    
    private static final int DEFAULT_API_QUOTA = 50;
    
    /**
     * Creates a token for a user via direct authentication (API flow)
     */
    @Transactional
    public TokenResponseDto createTokenForUser(UserEntity user, 
                                             String deviceId, 
                                             String deviceType, 
                                             String ipAddress,
                                             String userAgent,
                                             Set<String> scopes) {
        
        // Check for rate limiting by IP
        checkIpRateLimiting(ipAddress);
        
        // Generate JWTs
        String tokenId = UUID.randomUUID().toString();
        Instant now = Instant.now();
        int accessTokenValidity = oidcProperties.getToken().getAccessTokenValiditySeconds();
        int refreshTokenValidity = oidcProperties.getToken().getRefreshTokenValiditySeconds();
        
        // Access token expiry
        Instant accessExpiry = now.plusSeconds(accessTokenValidity);
        
        // Refresh token expiry
        Instant refreshExpiry = now.plusSeconds(refreshTokenValidity);
        
        // Create claims for access token
        Map<String, Object> claims = createStandardClaims(user, scopes);
        claims.put("deviceId", deviceId); // Device binding
        claims.put("token_type", "access_token");
        
        // Build access token
        String accessToken = Jwts.builder()
            .setClaims(claims)
            .setId(tokenId)
            .setSubject(user.getSub())
            .setIssuer("AlicoBank")
            .setIssuedAt(Date.from(now))
            .setExpiration(Date.from(accessExpiry))
            .setAudience("api.alicobanking.com")
            .signWith(jwtSigningKey, SignatureAlgorithm.HS256)
            .compact();
            
        // Build refresh token with minimal claims
        Map<String, Object> refreshClaims = new HashMap<>();
        refreshClaims.put("token_type", "refresh_token");
        refreshClaims.put("deviceId", deviceId);
        
        String refreshTokenId = UUID.randomUUID().toString();
        String refreshToken = Jwts.builder()
            .setClaims(refreshClaims)
            .setId(refreshTokenId)
            .setSubject(user.getSub())
            .setIssuer("AlicoBank")
            .setIssuedAt(Date.from(now))
            .setExpiration(Date.from(refreshExpiry))
            .setAudience("api.alicobanking.com")
            .signWith(jwtSigningKey, SignatureAlgorithm.HS256)
            .compact();
        
        // Save token in database
        OidcTokenEntity tokenEntity = new OidcTokenEntity();
        tokenEntity.setTokenId(tokenId);
        tokenEntity.setAccessTokenHash(hashToken(accessToken));
        tokenEntity.setRefreshTokenHash(hashToken(refreshToken));
        
        // For backward compatibility
        tokenEntity.setAccessToken(accessToken);
        tokenEntity.setRefreshToken(refreshToken);
        
        tokenEntity.setUser(user);
        tokenEntity.setScope(String.join(" ", scopes));
        tokenEntity.setTokenType(OidcTokenEntity.TokenType.ACCESS_TOKEN);
        tokenEntity.setIssuedAt(now);
        tokenEntity.setAccessTokenExpiresAt(accessExpiry);
        tokenEntity.setRefreshTokenExpiresAt(refreshExpiry);
        tokenEntity.setQuota(DEFAULT_API_QUOTA);
        tokenEntity.setDeviceId(deviceId);
        tokenEntity.setDeviceType(deviceType);
        tokenEntity.setIpAddress(ipAddress);
        tokenEntity.setUserAgent(userAgent);
        
        tokenRepository.save(tokenEntity);
        
        // Return response
        return TokenResponseDto.builder()
            .accessToken(accessToken)
            .refreshToken(refreshToken)
            .tokenType("Bearer")
            .expiresIn(accessTokenValidity)
            .issuedAt(now.toEpochMilli())
            .scope(String.join(" ", scopes))
            .build();
    }
    
    /**
     * Creates a token for a client via OAuth2 flow
     */
    @Transactional
    public TokenResponseDto createTokenForClient(UserEntity user, 
                                               OidcClientEntity client,
                                               String deviceId, 
                                               String ipAddress,
                                               Set<String> scopes) {
        
        // Generate tokens
        String tokenId = UUID.randomUUID().toString();
        Instant now = Instant.now();
        
        // Use client-specific token validity if available, otherwise default
        int accessTokenValidity = client.getAccessTokenValiditySeconds() != null ? 
            client.getAccessTokenValiditySeconds() : 
            oidcProperties.getToken().getAccessTokenValiditySeconds();
            
        int refreshTokenValidity = client.getRefreshTokenValiditySeconds() != null ? 
            client.getRefreshTokenValiditySeconds() : 
            oidcProperties.getToken().getRefreshTokenValiditySeconds();
        
        Instant accessExpiry = now.plusSeconds(accessTokenValidity);
        Instant refreshExpiry = now.plusSeconds(refreshTokenValidity);
        
        // Create standard claims
        Map<String, Object> claims = createStandardClaims(user, scopes);
        claims.put("azp", client.getClientId()); // Authorized party = client ID
        claims.put("token_type", "access_token");
        
        // Build tokens
        String accessToken = Jwts.builder()
            .setClaims(claims)
            .setId(tokenId)
            .setSubject(user.getSub())
            .setIssuer("AlicoBank")
            .setIssuedAt(Date.from(now))
            .setExpiration(Date.from(accessExpiry))
            .setAudience("api.alicobanking.com")
            .signWith(jwtSigningKey, SignatureAlgorithm.HS256)
            .compact();
        
        // Refresh token with minimal claims
        Map<String, Object> refreshClaims = new HashMap<>();
        refreshClaims.put("token_type", "refresh_token");
        refreshClaims.put("azp", client.getClientId());
        
        String refreshTokenId = UUID.randomUUID().toString();
        String refreshToken = Jwts.builder()
            .setClaims(refreshClaims)
            .setId(refreshTokenId)
            .setSubject(user.getSub())
            .setIssuer("AlicoBank")
            .setIssuedAt(Date.from(now))
            .setExpiration(Date.from(refreshExpiry))
            .setAudience("api.alicobanking.com")
            .signWith(jwtSigningKey, SignatureAlgorithm.HS256)
            .compact();
        
        // Save to database
        OidcTokenEntity tokenEntity = new OidcTokenEntity();
        tokenEntity.setTokenId(tokenId);
        tokenEntity.setAccessTokenHash(hashToken(accessToken));
        tokenEntity.setRefreshTokenHash(hashToken(refreshToken));
        
        // For backward compatibility
        tokenEntity.setAccessToken(accessToken);
        tokenEntity.setRefreshToken(refreshToken);
        
        tokenEntity.setUser(user);
        tokenEntity.setClient(client);
        tokenEntity.setScope(String.join(" ", scopes));
        tokenEntity.setTokenType(OidcTokenEntity.TokenType.ACCESS_TOKEN);
        tokenEntity.setIssuedAt(now);
        tokenEntity.setAccessTokenExpiresAt(accessExpiry);
        tokenEntity.setRefreshTokenExpiresAt(refreshExpiry);
        tokenEntity.setDeviceId(deviceId);
        tokenEntity.setIpAddress(ipAddress);
        
        tokenRepository.save(tokenEntity);
        
        // Generate ID token for OpenID Connect flows if requested
        String idToken = null;
        if (scopes.contains("openid")) {
            idToken = createIdToken(user, client, accessToken, tokenId, now, accessExpiry);
        }
        
        // Return response
        return TokenResponseDto.builder()
            .accessToken(accessToken)
            .refreshToken(refreshToken)
            .idToken(idToken)
            .tokenType("Bearer")
            .expiresIn(accessTokenValidity)
            .issuedAt(now.toEpochMilli())
            .scope(String.join(" ", scopes))
            .build();
    }
    
    /**
     * Create ID token for OpenID Connect
     */
    private String createIdToken(UserEntity user, 
                              OidcClientEntity client, 
                              String accessToken, 
                              String tokenId,
                              Instant now,
                              Instant expiry) {
        
        // Create standard OIDC claims for ID token
        Map<String, Object> claims = new HashMap<>();
        
        // Standard claims
        claims.put("sub", user.getSub());
        claims.put("azp", client.getClientId());
        claims.put("at_hash", hashToken(accessToken).substring(0, 20)); // Shortened hash of access token
        
        // User profile claims
        if (user.getName() != null) claims.put("name", user.getName());
        if (user.getEmail() != null) {
            claims.put("email", user.getEmail());
            claims.put("email_verified", user.isEmailVerified());
        }
        if (user.getGivenName() != null) claims.put("given_name", user.getGivenName());
        if (user.getFamilyName() != null) claims.put("family_name", user.getFamilyName());
        if (user.getPicture() != null) claims.put("picture", user.getPicture());
        
        // Build ID token
        return Jwts.builder()
            .setClaims(claims)
            .setId(tokenId + "-id")
            .setIssuer("AlicoBank")
            .setIssuedAt(Date.from(now))
            .setExpiration(Date.from(expiry))
            .setAudience(client.getClientId())
            .signWith(jwtSigningKey, SignatureAlgorithm.HS256)
            .compact();
    }
    
    /**
     * Create standard JWT claims from user and scopes
     */
    private Map<String, Object> createStandardClaims(UserEntity user, Set<String> scopes) {
        Map<String, Object> claims = new HashMap<>();
        
        // Get roles from user
        Set<String> roles = user.getRoles().stream()
            .map(role -> role.getRoleName())
            .collect(Collectors.toSet());
            
        claims.put("roles", roles);
        claims.put("sub", user.getSub());
        claims.put("scope", String.join(" ", scopes));
        
        // Add user profile data based on scopes
        if (scopes.contains("profile")) {
            if (user.getName() != null) claims.put("name", user.getName());
            if (user.getGivenName() != null) claims.put("given_name", user.getGivenName());
            if (user.getFamilyName() != null) claims.put("family_name", user.getFamilyName());
        }
        
        if (scopes.contains("email") && user.getEmail() != null) {
            claims.put("email", user.getEmail());
        }
        
        return claims;
    }
    
    /**
     * Create a SHA-256 hash of a token for secure storage
     */
    private String hashToken(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(token.getBytes());
            return Base64.getEncoder().encodeToString(hash);
        } catch (NoSuchAlgorithmException e) {
            log.error("Failed to hash token", e);
            return passwordEncoder.encode(token); // Fallback to password encoder
        }
    }
    
    /**
     * Check if a token is valid and return its associated entity
     */
    @Transactional(readOnly = true)
    public OidcTokenEntity validateToken(String token) {
        try {
            // Parse token to get ID and basic validation
            Claims claims = Jwts.parserBuilder()
                .setSigningKey(jwtSigningKey)
                .build()
                .parseClaimsJws(token)
                .getBody();
                
            String tokenId = claims.getId();
            
            // Look up token in database
            Optional<OidcTokenEntity> tokenEntity = tokenRepository.findByTokenId(tokenId);
            
            // Backward compatibility - check by access token as well
            if (tokenEntity.isEmpty()) {
                tokenEntity = tokenRepository.findByAccessToken(token);
            }
            
            if (tokenEntity.isEmpty()) {
                throw OidcException.invalidToken();
            }
            
            OidcTokenEntity entity = tokenEntity.get();
            
            // Additional validations
            if (entity.isRevoked()) {
                throw OidcException.revokedToken();
            }
            
            if (Boolean.TRUE.equals(entity.getKillSwitch())) {
                throw OidcException.revokedToken();
            }
            
            if (entity.isExpired()) {
                throw OidcException.expiredToken();
            }
            
            // Check quota if this is an API call
            if (entity.getQuota() != null && entity.getQuota() <= 0) {
                throw OidcException.quotaExceeded();
            }
            
            return entity;
        } catch (Exception e) {
            if (e instanceof OidcException) {
                throw e;
            }
            throw OidcException.invalidToken();
        }
    }
    
    /**
     * Refresh a token using a refresh token
     */
    @Transactional
    public TokenResponseDto refreshToken(String refreshToken, String deviceId, String ipAddress) {
        try {
            // Parse token to get claims
            Claims claims = Jwts.parserBuilder()
                .setSigningKey(jwtSigningKey)
                .build()
                .parseClaimsJws(refreshToken)
                .getBody();
                
            // Verify it's a refresh token
            String tokenType = claims.get("token_type", String.class);
            if (!"refresh_token".equals(tokenType)) {
                throw OidcException.invalidGrant();
            }
            
            // Get token from database by hash
            String tokenHash = hashToken(refreshToken);
            Optional<OidcTokenEntity> tokenOpt = tokenRepository.findByRefreshTokenHash(tokenHash);
            
            // Backward compatibility - check by refresh token directly
            if (tokenOpt.isEmpty()) {
                tokenOpt = tokenRepository.findByRefreshToken(refreshToken);
            }
            
            if (tokenOpt.isEmpty()) {
                throw OidcException.invalidGrant();
            }
            
            OidcTokenEntity oldToken = tokenOpt.get();
            
            // Validate token
            if (oldToken.isRevoked() || Boolean.TRUE.equals(oldToken.getKillSwitch())) {
                throw OidcException.revokedToken();
            }
            
            if (Instant.now().isAfter(oldToken.getRefreshTokenExpiresAt())) {
                throw OidcException.expiredToken();
            }
            
            // Verify device binding if applicable
            String boundDeviceId = claims.get("deviceId", String.class);
            if (boundDeviceId != null && !boundDeviceId.equals(deviceId)) {
                throw OidcException.deviceMismatch();
            }
            
            // Revoke old token
            oldToken.setRevoked(true);
            tokenRepository.save(oldToken);
            
            // Create new token
            Set<String> scopes = new HashSet<>(Arrays.asList(oldToken.getScope().split(" ")));
            UserEntity user = oldToken.getUser();
            
            // If this was a client token, use client flow
            if (oldToken.getClient() != null) {
                return createTokenForClient(
                    user,
                    oldToken.getClient(),
                    deviceId,
                    ipAddress,
                    scopes
                );
            } else {
                // Otherwise use direct flow
                return createTokenForUser(
                    user,
                    deviceId,
                    oldToken.getDeviceType(),
                    ipAddress,
                    oldToken.getUserAgent(),
                    scopes
                );
            }
        } catch (Exception e) {
            if (e instanceof OidcException) {
                throw e;
            }
            throw OidcException.invalidGrant();
        }
    }
    
    /**
     * Revoke a token
     */
    @Transactional
    public void revokeToken(String token) {
        try {
            // Parse token to get ID
            Claims claims = Jwts.parserBuilder()
                .setSigningKey(jwtSigningKey)
                .build()
                .parseClaimsJws(token)
                .getBody();
                
            String tokenId = claims.getId();
            
            // Mark as revoked in database
            tokenRepository.revokeToken(tokenId);
        } catch (Exception e) {
            // Silently ignore invalid tokens
            log.debug("Failed to revoke token", e);
        }
    }
    
    /**
     * Revoke all tokens for a user
     */
    @Transactional
    public void revokeAllUserTokens(Long userId) {
        tokenRepository.revokeAllUserTokens(userId);
    }
    
    /**
     * Apply kill switch to all user tokens
     */
    @Transactional
    public void killSwitchAllUserTokens(Long userId) {
        tokenRepository.killSwitchAllUserTokens(userId);
    }
    
    /**
     * Decrement quota for a token
     */
    @Transactional
    public boolean decrementQuota(String tokenId) {
        int updated = tokenRepository.decrementQuota(tokenId);
        return updated > 0;
    }
    
    /**
     * Check IP rate limiting to prevent token generation abuse
     */
    private void checkIpRateLimiting(String ipAddress) {
        // Limit to 10 tokens per hour from the same IP to prevent abuse
        Instant oneHourAgo = Instant.now().minusSeconds(3600);
        long tokenCount = tokenRepository.countTokensIssuedFromIpSince(ipAddress, oneHourAgo);
        
        if (tokenCount >= 10) {
            throw OidcException.rateLimitExceeded();
        }
    }
    
    /**
     * Scheduled job to clean up expired tokens
     */
    @Scheduled(cron = "0 0 * * * *") // Every hour
    @Transactional
    public void cleanupExpiredTokens() {
        Instant now = Instant.now();
        int deleted = tokenRepository.deleteExpiredTokens(now);
        log.debug("Deleted {} expired tokens", deleted);
    }
}