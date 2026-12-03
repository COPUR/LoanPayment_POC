package com.alico.loanservice.infrastructure.adapter.persistence.repository;

import com.alico.loanservice.infrastructure.adapter.persistence.entity.LoanRedistributionJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SpringDataLoanRedistributionRepository extends JpaRepository<LoanRedistributionJpaEntity, Long> {
}
