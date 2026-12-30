package com.alico.loanservice.repository;
import com.alico.loanservice.entity.LoanAgreement;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface LoanAgreementRepository extends JpaRepository<LoanAgreement, Long> {
    // Custom JPQL query to find loan agreements by loan status
    @Query("SELECT la FROM LoanAgreement la WHERE la.enumLoanAgreementStatus  = :loanStatus")
    List<LoanAgreement> findLoanAgreementsByStatus(@Param("loanStatus") String loanStatus);

    // Custom native SQL query to find loan agreements by payer CIF
    @Query(value = "SELECT * FROM loan_agreements WHERE payer_cif = :payerCIF", nativeQuery = true)


    List<LoanAgreement> findLoanAgreementsByPayerCIF(@Param("payerCIF") String payerCIF);
    Optional<LoanAgreement> findByAgreementUUID(String uuid);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "3000"))
    @Query("SELECT la FROM LoanAgreement la WHERE la.agreementUUID = :uuid")
    Optional<LoanAgreement> findByAgreementUUIDForUpdate(@Param("uuid") String uuid);
}
