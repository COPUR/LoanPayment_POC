package com.alico.loanpaymentservice.repository;

import com.alico.loanpaymentservice.entity.LoanPaymentThreshold;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;


@Repository
public interface LoanPaymentThresholdRepository extends JpaRepository<LoanPaymentThreshold, Long> {

    Optional<LoanPaymentThreshold> findByThresholdKey(String thresholdKey);

    // If you want version checks or product code:
    Optional<LoanPaymentThreshold> findByThresholdKeyAndProductCode(String thresholdKey, String productCode);
}