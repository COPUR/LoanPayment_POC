package com.alico.loanservice.infrastructure.adapter.persistence.repository;

import com.alico.loanservice.infrastructure.adapter.persistence.entity.LoanAgreementJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SpringDataLoanAgreementRepository extends JpaRepository<LoanAgreementJpaEntity, Long> {
}
