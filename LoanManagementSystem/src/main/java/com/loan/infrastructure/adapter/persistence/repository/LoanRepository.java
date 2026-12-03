package com.loan.infrastructure.adapter.persistence.repository;

import com.loan.infrastructure.adapter.persistence.entity.LoanJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface LoanRepository extends JpaRepository<LoanJpaEntity, Long>, JpaSpecificationExecutor<LoanJpaEntity> {
}
