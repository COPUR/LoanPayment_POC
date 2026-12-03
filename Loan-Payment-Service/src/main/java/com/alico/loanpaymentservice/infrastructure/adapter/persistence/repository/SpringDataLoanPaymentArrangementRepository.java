package com.alico.loanpaymentservice.infrastructure.adapter.persistence.repository;

import com.alico.loanpaymentservice.infrastructure.adapter.persistence.entity.LoanPaymentArrangementJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SpringDataLoanPaymentArrangementRepository extends JpaRepository<LoanPaymentArrangementJpaEntity, Long> {
}
