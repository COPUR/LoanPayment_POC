package com.alico.bankwideservices.service;

import com.alico.bankwideservices.config.OidcProperties;
import com.alico.bankwideservices.dto.TokenResponseDto;
import com.alico.bankwideservices.entity.oidc.*;
import com.alico.bankwideservices.exception.OidcException;
import com.alico.bankwideservices.repository.OidcTokenRepository;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class TokenManagementServiceTest {

    private OidcTokenRepository tokenRepo;
    private OidcProperties properties;
    private SecretKey signingKey;
    private TokenManagementService service;

    @BeforeEach
    void setUp() {
        tokenRepo = mock(OidcTokenRepository.class);
        properties = new OidcProperties();
        signingKey = Keys.hmacShaKeyFor(
                "YourSecretKeyForSigningJWTTokensShouldBeLongEnough12345".getBytes(StandardCharsets.UTF_8));
        service = new TokenManagementService(tokenRepo, properties, signingKey, new BCryptPasswordEncoder());
    }

    private UserEntity sampleUser() {
        RoleEntity role = new RoleEntity();
        role.setRoleName("CUSTOMER");
        UserEntity user = new UserEntity();
        user.setId(1L);
        user.setSub("user-sub-1");
        user.setPreferredUsername("alice");
        user.setName("Alice Tester");
        user.setGivenName("Alice");
        user.setFamilyName("Tester");
        user.setEmail("alice@example.com");
        user.setEmailVerified(true);
        user.setPicture("https://example.com/a.png");
        user.setRoles(Set.of(role));
        return user;
    }

    @Test
    void createsValidatesRefreshesAndRevokesUserAndClientTokens() {
        UserEntity user = sampleUser();
        when(tokenRepo.countTokensIssuedFromIpSince(anyString(), any())).thenReturn(0L);
        when(tokenRepo.save(any(OidcTokenEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        TokenResponseDto userToken = service.createTokenForUser(
                user, "dev-1", "MOBILE", "10.0.0.1", "ua", Set.of("openid", "profile", "email"));
        assertThat(userToken.getAccessToken()).isNotBlank();
        assertThat(userToken.getRefreshToken()).isNotBlank();
        assertThat(userToken.getTokenType()).isEqualTo("Bearer");

        OidcClientEntity client = new OidcClientEntity();
        client.setClientId("elms-client");
        client.setClientName("ELMS");
        client.setAccessTokenValiditySeconds(600);
        client.setRefreshTokenValiditySeconds(7200);
        TokenResponseDto clientToken = service.createTokenForClient(
                user, client, "dev-1", "10.0.0.2", Set.of("openid", "profile", "email"));
        assertThat(clientToken.getIdToken()).isNotBlank();
        assertThat(clientToken.getExpiresIn()).isEqualTo(600);

        String jti = Jwts.parserBuilder().setSigningKey(signingKey).build()
                .parseClaimsJws(userToken.getAccessToken()).getBody().getId();
        OidcTokenEntity stored = new OidcTokenEntity();
        stored.setTokenId(jti);
        stored.setUser(user);
        stored.setScope("openid profile");
        stored.setDeviceType("MOBILE");
        stored.setUserAgent("ua");
        stored.setAccessToken(userToken.getAccessToken());
        stored.setRefreshToken(userToken.getRefreshToken());
        stored.setAccessTokenExpiresAt(Instant.now().plusSeconds(300));
        stored.setRefreshTokenExpiresAt(Instant.now().plusSeconds(3600));
        stored.setQuota(5);

        when(tokenRepo.findByTokenId(jti)).thenReturn(Optional.of(stored));
        assertThat(service.validateToken(userToken.getAccessToken())).isSameAs(stored);

        // Fallback lookup by raw access token
        when(tokenRepo.findByTokenId(jti)).thenReturn(Optional.empty());
        when(tokenRepo.findByAccessToken(userToken.getAccessToken())).thenReturn(Optional.of(stored));
        assertThat(service.validateToken(userToken.getAccessToken())).isSameAs(stored);

        // Refresh user token
        when(tokenRepo.findByRefreshTokenHash(anyString())).thenReturn(Optional.empty());
        when(tokenRepo.findByRefreshToken(userToken.getRefreshToken())).thenReturn(Optional.of(stored));
        TokenResponseDto refreshed = service.refreshToken(userToken.getRefreshToken(), "dev-1", "10.0.0.1");
        assertThat(refreshed.getAccessToken()).isNotBlank();
        assertThat(stored.isRevoked()).isTrue();

        // Refresh client token
        stored.setRevoked(false);
        stored.setClient(client);
        TokenResponseDto clientRefreshed = service.refreshToken(userToken.getRefreshToken(), "dev-1", "10.0.0.2");
        assertThat(clientRefreshed.getIdToken()).isNotBlank();

        // Revoke / quota / cleanup
        service.revokeToken(userToken.getAccessToken());
        verify(tokenRepo).revokeToken(jti);
        service.revokeToken("not-a-jwt");
        service.revokeAllUserTokens(1L);
        verify(tokenRepo).revokeAllUserTokens(1L);
        service.killSwitchAllUserTokens(1L);
        verify(tokenRepo).killSwitchAllUserTokens(1L);
        when(tokenRepo.decrementQuota(jti)).thenReturn(1);
        assertThat(service.decrementQuota(jti)).isTrue();
        when(tokenRepo.deleteExpiredTokens(any())).thenReturn(2);
        service.cleanupExpiredTokens();
        verify(tokenRepo).deleteExpiredTokens(any());
    }

    @Test
    void enforcesIpRateLimitAndValidationAndRefreshFailureBranches() {
        UserEntity user = sampleUser();
        when(tokenRepo.countTokensIssuedFromIpSince("1.2.3.4", Instant.now().minusSeconds(3600))).thenReturn(10L);
        when(tokenRepo.countTokensIssuedFromIpSince(eq("1.2.3.4"), any())).thenReturn(10L);
        assertThatThrownBy(() -> service.createTokenForUser(user, "d1", "WEB", "1.2.3.4", "ua", Set.of("openid")))
                .isInstanceOf(OidcException.class);

        String validJwt = Jwts.builder().setId("t-err").setSubject("user-sub-1")
                .signWith(signingKey, SignatureAlgorithm.HS256).compact();
        when(tokenRepo.findByTokenId("t-err")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.validateToken(validJwt)).isInstanceOf(OidcException.class);
        assertThatThrownBy(() -> service.validateToken("corrupt")).isInstanceOf(OidcException.class);

        OidcTokenEntity entity = new OidcTokenEntity();
        entity.setTokenId("t-err");
        entity.setAccessTokenExpiresAt(Instant.now().plusSeconds(60));
        entity.setRefreshTokenExpiresAt(Instant.now().plusSeconds(60));
        entity.setQuota(5);
        when(tokenRepo.findByTokenId("t-err")).thenReturn(Optional.of(entity));

        entity.setRevoked(true);
        assertThatThrownBy(() -> service.validateToken(validJwt)).isInstanceOf(OidcException.class);

        entity.setRevoked(false);
        entity.setKillSwitch(true);
        assertThatThrownBy(() -> service.validateToken(validJwt)).isInstanceOf(OidcException.class);

        entity.setKillSwitch(false);
        entity.setAccessTokenExpiresAt(Instant.now().minusSeconds(10));
        assertThatThrownBy(() -> service.validateToken(validJwt)).isInstanceOf(OidcException.class);

        entity.setAccessTokenExpiresAt(Instant.now().plusSeconds(60));
        entity.setQuota(0);
        assertThatThrownBy(() -> service.validateToken(validJwt)).isInstanceOf(OidcException.class);

        // Wrong token_type on refresh
        String accessTyped = Jwts.builder().setId("a1").claim("token_type", "access_token")
                .signWith(signingKey, SignatureAlgorithm.HS256).compact();
        assertThatThrownBy(() -> service.refreshToken(accessTyped, "d1", "10.0.0.1"))
                .isInstanceOf(OidcException.class);

        String refreshJwt = Jwts.builder().setId("r1").claim("token_type", "refresh_token")
                .claim("deviceId", "d1").signWith(signingKey, SignatureAlgorithm.HS256).compact();
        when(tokenRepo.findByRefreshTokenHash(anyString())).thenReturn(Optional.empty());
        when(tokenRepo.findByRefreshToken(refreshJwt)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.refreshToken(refreshJwt, "d1", "10.0.0.1"))
                .isInstanceOf(OidcException.class);

        when(tokenRepo.findByRefreshToken(refreshJwt)).thenReturn(Optional.of(entity));
        entity.setRevoked(true);
        assertThatThrownBy(() -> service.refreshToken(refreshJwt, "d1", "10.0.0.1"))
                .isInstanceOf(OidcException.class);

        entity.setRevoked(false);
        entity.setRefreshTokenExpiresAt(Instant.now().minusSeconds(5));
        assertThatThrownBy(() -> service.refreshToken(refreshJwt, "d1", "10.0.0.1"))
                .isInstanceOf(OidcException.class);

        entity.setRefreshTokenExpiresAt(Instant.now().plusSeconds(300));
        assertThatThrownBy(() -> service.refreshToken(refreshJwt, "wrong-device", "10.0.0.1"))
                .isInstanceOf(OidcException.class);
        assertThatThrownBy(() -> service.refreshToken("bad-token", "d1", "10.0.0.1"))
                .isInstanceOf(OidcException.class);
    }
}
