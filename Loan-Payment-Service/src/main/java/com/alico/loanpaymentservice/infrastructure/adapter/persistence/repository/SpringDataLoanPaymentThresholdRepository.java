package com.alico.loanpaymentservice.infrastructure.adapter.persistence.repository;

import com.alico.loanpaymentservice.infrastructure.adapter.persistence.entity.LoanPaymentThresholdJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SpringDataLoanPaymentThresholdRepository extends JpaRepository<LoanPaymentThresholdJpaEntity, Long> {
}
