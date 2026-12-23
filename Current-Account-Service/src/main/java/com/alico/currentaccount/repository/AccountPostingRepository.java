package com.alico.currentaccount.repository;

import com.alico.currentaccount.domain.AccountPosting;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface AccountPostingRepository extends JpaRepository<AccountPosting, Long> {
    Optional<AccountPosting> findByTransactionReference(String transactionReference);
}
