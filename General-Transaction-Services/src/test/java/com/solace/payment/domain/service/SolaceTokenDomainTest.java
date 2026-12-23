package com.solace.payment.domain.service;

import com.solace.payment.domain.events.TokenRevokedEvent;
import com.solace.payment.domain.model.Token;
import com.solace.payment.domain.model.TokenAlreadyRevokedException;
import com.solace.payment.domain.model.TokenId;
import com.solace.payment.domain.model.TokenStatus;
import com.solace.payment.domain.repository.TokenRepository;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SolaceTokenDomainTest {

    @Test
    void tokenLifecycleCreateValidatePermissionRevokeAndExpiryWork() {
        Map<String, Token> store = new HashMap<>();
        TokenRepository repo = new TokenRepository() {
            @Override
            public void save(Token token) {
                store.put(token.getTokenId(), token);
            }

            @Override
            public Optional<Token> findById(String tokenId) {
                return Optional.ofNullable(store.get(tokenId));
            }

            @Override
            public void deleteById(String tokenId) {
                store.remove(tokenId);
            }
        };
        TokenService service = new TokenService(repo);

        Token created = service.createToken("alice", Set.of("PAYMENT_WRITE", "CUSTOMER"), 3600);
        assertThat(created.getSubject()).isEqualTo("alice");
        assertThat(created.getStatus()).isEqualTo(TokenStatus.ACTIVE);
        assertThat(created.getIssuedAt()).isBefore(created.getExpiresAt());
        assertThat(service.validateToken(created.getTokenId())).isTrue();
        assertThat(service.hasPermission(created.getTokenId(), "PAYMENT_WRITE")).isTrue();
        assertThat(service.hasPermission(created.getTokenId(), "ADMIN")).isFalse();
        assertThat(service.getToken(created.getTokenId())).isPresent();

        service.revokeToken(created.getTokenId(), "compromised");
        assertThat(created.getStatus()).isEqualTo(TokenStatus.REVOKED);
        assertThat(created.getRevocationReason()).isEqualTo("compromised");
        assertThat(service.validateToken(created.getTokenId())).isFalse();
        assertThat(service.hasPermission(created.getTokenId(), "PAYMENT_WRITE")).isFalse();

        assertThatThrownBy(() -> service.revokeToken(created.getTokenId(), "again"))
                .isInstanceOf(TokenAlreadyRevokedException.class);
        assertThatThrownBy(() -> service.revokeToken("missing-id", "n/a"))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> service.createToken("bad", Set.of("READ"), -60))
                .isInstanceOf(IllegalArgumentException.class);
        Token expired = new Token("exp-1", "bob", Set.of("READ"),
                Instant.now().minusSeconds(120), Instant.now().minusSeconds(10), TokenStatus.ACTIVE, null);
        repo.save(expired);
        assertThat(expired.isExpired()).isTrue();
        assertThat(service.validateToken(expired.getTokenId())).isFalse();

        TokenRevokedEvent event = new TokenRevokedEvent(created, "compromised");
        assertThat(event.getTokenId()).isEqualTo(created.getTokenId());
        assertThat(event.getSubject()).isEqualTo("alice");
        assertThat(event.getReason()).isEqualTo("compromised");
        assertThat(event.getRevokedAt()).isNotNull();
    }

    @Test
    void tokenValueObjectsAndRehydrationValidateInvariants() {
        Instant now = Instant.now();
        assertThatThrownBy(() -> new Token("sub", Set.of("A"), now, now.minusSeconds(10)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TokenId(" "))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TokenId(null))
                .isInstanceOf(IllegalArgumentException.class);

        TokenId id1 = new TokenId("tok-1");
        TokenId id2 = new TokenId("tok-1");
        TokenId id3 = new TokenId("tok-2");
        assertThat(id1).isEqualTo(id2).isNotEqualTo(id3).hasSameHashCodeAs(id2);
        assertThat(id1.toString()).isEqualTo("tok-1");

        Token rehydrated = new Token("tok-1", "carol", Set.of("ROLE_USER"), now, now.plusSeconds(300), TokenStatus.ACTIVE, null);
        Token copy = new Token("tok-1", "carol", Set.of("ROLE_USER"), now, now.plusSeconds(300), TokenStatus.ACTIVE, null);
        assertThat(rehydrated).isEqualTo(copy).hasSameHashCodeAs(copy);
        assertThat(rehydrated.getRoles()).containsExactly("ROLE_USER");
    }
}
