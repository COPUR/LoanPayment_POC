package com.alico.bankwideservices.service;

import com.alico.bankwideservices.dto.ApiResourceRegisterRequest;
import com.alico.bankwideservices.dto.TokenResponseDto;
import com.alico.bankwideservices.entity.PartyDataEntity;
import com.alico.bankwideservices.entity.oidc.ApiResourceEntity;
import com.alico.bankwideservices.entity.oidc.OidcTokenEntity;
import com.alico.bankwideservices.entity.oidc.RoleEntity;
import com.alico.bankwideservices.entity.oidc.UserEntity;
import com.alico.bankwideservices.events.Token;
import com.alico.bankwideservices.events.TokenRevokedEvent;
import com.alico.bankwideservices.exception.OidcException;
import com.alico.bankwideservices.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AuthenticationAndLifecycleTest {

    @Test
    void authenticationManagementHandlesSuccessLockoutDisabledAndParamValidation() {
        UserRepository userRepo = mock(UserRepository.class);
        TokenManagementService tokenService = mock(TokenManagementService.class);
        PartyDataRepository partyRepo = mock(PartyDataRepository.class);
        PartyDataManagementService partyService = new PartyDataManagementService(partyRepo);
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        AuthenticationManagementService authSvc =
                new AuthenticationManagementService(userRepo, tokenService, partyService, encoder);

        // Missing parameters
        assertThatThrownBy(() -> authSvc.authenticate("", "pw", "d1", "WEB", "1.1.1.1", "2.0", "ua"))
                .isInstanceOf(OidcException.class);
        assertThatThrownBy(() -> authSvc.authenticate("u", "", "d1", "WEB", "1.1.1.1", "2.0", "ua"))
                .isInstanceOf(OidcException.class);
        assertThatThrownBy(() -> authSvc.authenticate("u", "pw", "", "WEB", "1.1.1.1", "2.0", "ua"))
                .isInstanceOf(OidcException.class);
        assertThatThrownBy(() -> authSvc.authenticate("u", "pw", "d1", "", "1.1.1.1", "2.0", "ua"))
                .isInstanceOf(OidcException.class);
        assertThatThrownBy(() -> authSvc.authenticate("u", "pw", "d1", "WEB", "", "2.0", "ua"))
                .isInstanceOf(OidcException.class);

        RoleEntity role = new RoleEntity();
        role.setRoleName("USER");
        UserEntity user = new UserEntity();
        user.setId(9L);
        user.setPreferredUsername("bob");
        user.setPasswordHash(encoder.encode("secret"));
        user.setRoles(Set.of(role));
        user.setFailedLoginAttempts(2);

        when(userRepo.findByPreferredUsername("bob")).thenReturn(Optional.of(user));
        when(userRepo.findByPreferredUsername("unknown")).thenReturn(Optional.empty());
        when(tokenService.createTokenForUser(any(), any(), any(), any(), any(), any()))
                .thenReturn(TokenResponseDto.builder().accessToken("acc").build());

        assertThatThrownBy(() -> authSvc.authenticate("unknown", "pw", "d1", "WEB", "1.1.1.1", null, "ua"))
                .isInstanceOf(OidcException.class);

        // Success resets failed attempts and records party data
        TokenResponseDto dto = authSvc.authenticate("bob", "secret", "d1", "WEB", "1.1.1.1", "2.1.0", "ua");
        assertThat(dto.getAccessToken()).isEqualTo("acc");
        assertThat(user.getFailedLoginAttempts()).isZero();
        verify(partyRepo).save(any(PartyDataEntity.class));

        // Invalid client version (<2)
        assertThatThrownBy(() -> authSvc.authenticate("bob", "secret", "d1", "WEB", "1.1.1.1", "1.5.0", "ua"))
                .isInstanceOf(OidcException.class);
        // Malformed client version logs warning and still authenticates
        assertThat(authSvc.authenticate("bob", "secret", "d1", "WEB", "1.1.1.1", "bad-ver", "ua").getAccessToken())
                .isEqualTo("acc");

        // Wrong password increments failed attempts and locks on 5th
        user.setFailedLoginAttempts(4);
        assertThatThrownBy(() -> authSvc.authenticate("bob", "wrong", "d1", "WEB", "1.1.1.1", "2.0", "ua"))
                .isInstanceOf(OidcException.class);
        assertThat(user.getLockedUntil()).isNotNull();

        // Locked & disabled checks
        assertThatThrownBy(() -> authSvc.authenticate("bob", "secret", "d1", "WEB", "1.1.1.1", "2.0", "ua"))
                .isInstanceOf(OidcException.class);
        user.setLockedUntil(null);
        user.setKillSwitchEnabled(true);
        assertThatThrownBy(() -> authSvc.authenticate("bob", "secret", "d1", "WEB", "1.1.1.1", "2.0", "ua"))
                .isInstanceOf(OidcException.class);

        // Revoke/killSwitch helpers
        authSvc.revokeAllUserTokens("bob");
        verify(tokenService).revokeAllUserTokens(9L);
        authSvc.killSwitchUser("bob");
        verify(tokenService).killSwitchAllUserTokens(9L);
        assertThatThrownBy(() -> authSvc.revokeAllUserTokens("missing")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> authSvc.killSwitchUser("missing")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void tokenLifecycleAndAuthorizationAndDomainTokenBehaviorsWork() {
        TokenRepository legacyTokenRepo = mock(TokenRepository.class);
        TokenLifecycleManagementService lifecycle = new TokenLifecycleManagementService(legacyTokenRepo);

        UserEntity u = new UserEntity();
        u.setPreferredUsername("alice");
        OidcTokenEntity tok = new OidcTokenEntity();
        tok.setTokenId("t1");
        tok.setQuota(2);
        tok.setKillSwitch(false);
        tok.setUser(u);

        when(legacyTokenRepo.findByTokenId("t1")).thenReturn(Optional.of(tok));
        assertThat(lifecycle.findToken("t1")).isPresent();
        assertThat(lifecycle.decrementQuota("t1")).isTrue();
        assertThat(tok.getQuota()).isEqualTo(1);

        tok.setQuota(0);
        assertThat(lifecycle.decrementQuota("t1")).isFalse();
        tok.setKillSwitch(true);
        assertThat(lifecycle.decrementQuota("t1")).isFalse();
        when(legacyTokenRepo.findByTokenId("missing")).thenReturn(Optional.empty());
        assertThat(lifecycle.decrementQuota("missing")).isFalse();

        tok.setKillSwitch(false);
        lifecycle.killSwitchToken("t1");
        assertThat(tok.getKillSwitch()).isTrue();

        tok.setKillSwitch(false);
        when(legacyTokenRepo.findAll()).thenReturn(List.of(tok));
        lifecycle.killSwitchUserTokens("alice");
        assertThat(tok.getKillSwitch()).isTrue();

        // AuthorizationService
        ApiResourceRepository apiRepo = mock(ApiResourceRepository.class);
        RoleRepository roleRepo = mock(RoleRepository.class);
        AuthorizationService authz = new AuthorizationService(apiRepo, roleRepo);

        ApiResourceRegisterRequest req = new ApiResourceRegisterRequest();
        req.setHttpMethod("POST");
        req.setPath("/api/v1/loan");
        req.setResourceName("CreateLoan");
        req.setRoleNames(List.of("ROLE_ADMIN"));

        RoleEntity adminRole = new RoleEntity();
        adminRole.setRoleName("ROLE_ADMIN");
        when(apiRepo.findByHttpMethodAndPath("POST", "/api/v1/loan")).thenReturn(Optional.empty());
        when(roleRepo.findByRoleName("ROLE_ADMIN")).thenReturn(Optional.of(adminRole));
        authz.registerApiResource(req);
        verify(apiRepo).save(any(ApiResourceEntity.class));

        when(apiRepo.findByHttpMethodAndPath("POST", "/api/v1/loan")).thenReturn(Optional.of(new ApiResourceEntity()));
        assertThatThrownBy(() -> authz.registerApiResource(req)).isInstanceOf(RuntimeException.class);

        when(apiRepo.findByHttpMethodAndPath("GET", "/x")).thenReturn(Optional.empty());
        req.setHttpMethod("GET");
        req.setPath("/x");
        when(roleRepo.findByRoleName("ROLE_ADMIN")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> authz.registerApiResource(req)).isInstanceOf(RuntimeException.class);

        // Domain Token + TokenRevokedEvent
        Token domainTok = new Token("alice", Set.of("READ"), Instant.now(), Instant.now().plusSeconds(60));
        TokenRevokedEvent revokedEvent = new TokenRevokedEvent(domainTok, "audit");
        assertThat(revokedEvent.getTokenId()).isEqualTo(domainTok.getTokenId());
        assertThat(revokedEvent.getSubject()).isEqualTo("alice");
        assertThat(revokedEvent.getReason()).isEqualTo("audit");
        assertThat(revokedEvent.getRevokedAt()).isNotNull();
    }
}
