package com.alico.currentaccount.repository;

import com.alico.currentaccount.domain.OutboxEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, Long> {

    @Query(value = "SELECT * FROM current_account.outbox_events WHERE published = false ORDER BY id ASC LIMIT :limit FOR UPDATE SKIP LOCKED", nativeQuery = true)
    List<OutboxEvent> findPendingBatchForUpdateSkipLocked(@Param("limit") int limit);

    List<OutboxEvent> findByAggregateId(String aggregateId);
}
