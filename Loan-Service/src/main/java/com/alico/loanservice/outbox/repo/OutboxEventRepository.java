package com.alico.loanservice.outbox.repo;


import com.alico.loanservice.outbox.events.OutboxLoanEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface OutboxEventRepository extends JpaRepository<OutboxLoanEvent, Long> {

    // Find events not yet published
    List<OutboxLoanEvent> findByPublishedFalse();
}