package com.alico.bankwideservices.infrastructure.adapter.persistence.repository;

import com.alico.bankwideservices.infrastructure.adapter.persistence.entity.RoleJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SpringDataRoleRepository extends JpaRepository<RoleJpaEntity, Long> {
}
