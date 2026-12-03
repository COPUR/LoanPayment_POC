package com.alico.bankwideservices.infrastructure.adapter.persistence.repository;

import com.alico.bankwideservices.infrastructure.adapter.persistence.entity.ApiResourceJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SpringDataApiResourceRepository extends JpaRepository<ApiResourceJpaEntity, Long> {
}
