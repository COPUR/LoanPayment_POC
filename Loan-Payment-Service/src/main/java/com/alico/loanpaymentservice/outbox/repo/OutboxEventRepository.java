package com.alico.loanpaymentservice.outbox.repo;

import com.alico.loanpaymentservice.outbox.events.OutboxEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, Long> {

    List<OutboxEvent> findByPublishedFalse();

    @Query(value = "SELECT * FROM loan_payment.outbox_events WHERE published = false ORDER BY id ASC LIMIT :limit FOR UPDATE SKIP LOCKED", nativeQuery = true)
    List<OutboxEvent> findPendingBatchForUpdateSkipLocked(@Param("limit") int limit);
}
