package com.alico.bankwideservices.repository;

import com.alico.bankwideservices.entity.oidc.OidcTokenEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface TokenRepository extends JpaRepository<OidcTokenEntity, Long> {
    Optional<OidcTokenEntity> findByTokenId(String tokenId);
}