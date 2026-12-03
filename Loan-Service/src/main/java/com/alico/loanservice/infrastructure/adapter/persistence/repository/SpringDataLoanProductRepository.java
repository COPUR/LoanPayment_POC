package com.alico.loanservice.infrastructure.adapter.persistence.repository;

import com.alico.loanservice.infrastructure.adapter.persistence.entity.LoanProductJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SpringDataLoanProductRepository extends JpaRepository<LoanProductJpaEntity, Long> {
}
