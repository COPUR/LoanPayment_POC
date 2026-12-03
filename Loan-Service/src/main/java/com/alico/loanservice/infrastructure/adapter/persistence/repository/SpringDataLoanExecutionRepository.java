package com.alico.loanservice.infrastructure.adapter.persistence.repository;

import com.alico.loanservice.infrastructure.adapter.persistence.entity.LoanExecutionJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SpringDataLoanExecutionRepository extends JpaRepository<LoanExecutionJpaEntity, Long> {
}
