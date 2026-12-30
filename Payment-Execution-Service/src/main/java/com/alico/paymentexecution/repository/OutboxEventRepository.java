package com.alico.paymentexecution.repository;

import com.alico.paymentexecution.domain.OutboxEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, Long> {

    @Query(value = "SELECT * FROM payment_execution.outbox_events WHERE published = false ORDER BY id ASC LIMIT :limit FOR UPDATE SKIP LOCKED", nativeQuery = true)
    List<OutboxEvent> findPendingBatchForUpdateSkipLocked(@Param("limit") int limit);

    @Transactional
    @Query(value = """
            UPDATE payment_execution.outbox_events
            SET claimed = true
            WHERE id IN (
                SELECT id FROM payment_execution.outbox_events
                WHERE published = false AND claimed = false
                ORDER BY id ASC
                LIMIT :limit
                FOR UPDATE SKIP LOCKED
            )
            RETURNING *
            """, nativeQuery = true)
    List<OutboxEvent> claimPendingBatchForUpdateSkipLocked(@Param("limit") int limit);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Transactional
    @Query(value = "UPDATE payment_execution.outbox_events SET published = true, claimed = false WHERE id IN (:ids)", nativeQuery = true)
    int markBatchPublished(@Param("ids") List<Long> ids);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Transactional
    @Query(value = "UPDATE payment_execution.outbox_events SET claimed = false WHERE id IN (:ids) AND published = false", nativeQuery = true)
    int releaseClaimedBatch(@Param("ids") List<Long> ids);

    List<OutboxEvent> findByTransactionReferenceOrderByIdAsc(String transactionReference);
}
