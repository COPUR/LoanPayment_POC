package com.alico.loanpaymentservice.infrastructure.adapter.persistence.repository;

import com.alico.loanpaymentservice.infrastructure.adapter.persistence.entity.LoanPaymentTxJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SpringDataLoanPaymentTxRepository extends JpaRepository<LoanPaymentTxJpaEntity, Long> {
}
