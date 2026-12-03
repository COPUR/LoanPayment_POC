package com.alico.bankwideservices.infrastructure.adapter.persistence.repository;

import com.alico.bankwideservices.infrastructure.adapter.persistence.entity.TokenJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SpringDataTokenRepository extends JpaRepository<TokenJpaEntity, Long> {
}
