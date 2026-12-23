package com.alico.loanservice.outbox.repo;

import com.alico.loanservice.outbox.events.OutboxLoanEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface OutboxEventRepository extends JpaRepository<OutboxLoanEvent, Long> {

    List<OutboxLoanEvent> findByPublishedFalse();

    @Query(value = "SELECT * FROM loan_service.outbox_events WHERE published = false ORDER BY id ASC LIMIT :limit FOR UPDATE SKIP LOCKED", nativeQuery = true)
    List<OutboxLoanEvent> findPendingBatchForUpdateSkipLocked(@Param("limit") int limit);
}
