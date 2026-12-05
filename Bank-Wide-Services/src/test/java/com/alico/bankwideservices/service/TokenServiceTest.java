package com.alico.bankwideservices.service;

import com.alico.bankwideservices.events.Token;
import com.alico.bankwideservices.exception.TokenAlreadyRevokedException;
import com.alico.bankwideservices.repository.DomainTokenStore;
import com.alico.bankwideservices.repository.InMemoryDomainTokenStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TokenServiceTest {

    private DomainTokenStore store;
    private TokenService service;

    @BeforeEach
    void setUp() {
        store = new InMemoryDomainTokenStore();
        service = new TokenService(store);
    }

    @Test
    void createTokenPersistsAValidTokenKeyedByStringId() {
        Token created = service.createToken("alice", Set.of("payments:read"), 60);

        assertThat(created.getTokenId()).isNotBlank();
        assertThat(created.getSubject()).isEqualTo("alice");
        assertThat(service.validateToken(created.getTokenId())).isTrue();
        assertThat(service.getToken(created.getTokenId())).contains(created);
    }

    @Test
    void validateTokenIsFalseForUnknownAndRevokedIds() {
        Token created = service.createToken("alice", Set.of("payments:read"), 60);

        assertThat(service.validateToken("missing-token")).isFalse();
        service.revokeToken(created.getTokenId(), "user logout");
        assertThat(service.validateToken(created.getTokenId())).isFalse();
    }

    @Test
    void hasPermissionRequiresAValidTokenAndMatchingRole() {
        Token created = service.createToken("alice", Set.of("payments:read"), 60);

        assertThat(service.hasPermission(created.getTokenId(), "payments:read")).isTrue();
        assertThat(service.hasPermission(created.getTokenId(), "payments:write")).isFalse();
        assertThat(service.hasPermission("missing-token", "payments:read")).isFalse();
    }

    @Test
    void revokeTokenRejectsUnknownIdsAndDoubleRevocation() {
        Token created = service.createToken("alice", Set.of("payments:read"), 60);

        assertThatThrownBy(() -> service.revokeToken("missing-token", "n/a"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("missing-token");

        service.revokeToken(created.getTokenId(), "user logout");
        Optional<Token> revoked = service.getToken(created.getTokenId());
        assertThat(revoked).isPresent();
        assertThat(revoked.get().getRevocationReason()).isEqualTo("user logout");

        assertThatThrownBy(() -> service.revokeToken(created.getTokenId(), "again"))
                .isInstanceOf(TokenAlreadyRevokedException.class);
    }

    @Test
    void getTokenReturnsEmptyForUnknownId() {
        assertThat(service.getToken("missing-token")).isEmpty();
    }
}
