package com.alico.paymentexecution.repository;

import com.alico.paymentexecution.domain.OutboxEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, Long> {

    @Query(value = "SELECT * FROM payment_execution.outbox_events WHERE published = false ORDER BY id ASC LIMIT :limit FOR UPDATE SKIP LOCKED", nativeQuery = true)
    List<OutboxEvent> findPendingBatchForUpdateSkipLocked(@Param("limit") int limit);

    List<OutboxEvent> findByTransactionReferenceOrderByIdAsc(String transactionReference);
}
