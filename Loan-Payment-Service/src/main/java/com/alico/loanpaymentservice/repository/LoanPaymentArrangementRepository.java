package com.alico.loanpaymentservice.repository;

import com.alico.loanpaymentservice.entity.LoanPaymentArrangement;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface LoanPaymentArrangementRepository extends JpaRepository<LoanPaymentArrangement, Long> {
    Optional<LoanPaymentArrangement> findByArrangementUUID(String arrangementUUID);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "3000"))
    @Query("SELECT a FROM LoanPaymentArrangement a WHERE a.arrangementUUID = :uuid")
    Optional<LoanPaymentArrangement> findByArrangementUUIDForUpdate(@Param("uuid") String uuid);
}
