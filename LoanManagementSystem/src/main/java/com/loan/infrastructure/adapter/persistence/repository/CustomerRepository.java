package com.loan.infrastructure.adapter.persistence.repository;

import com.loan.infrastructure.adapter.persistence.entity.CustomerJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface CustomerRepository extends JpaRepository<CustomerJpaEntity, Long> {
}
