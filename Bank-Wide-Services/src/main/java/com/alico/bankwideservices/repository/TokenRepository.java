package com.alico.bankwideservices.repository;

import com.alico.bankwideservices.entity.TokenEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface TokenRepository extends JpaRepository<TokenEntity, Long> {
    Optional<TokenEntity> findByTokenId(String tokenId);
}