package com.alico.loanpaymentservice.outbox.events.infrastructure.adapter.persistence.repository;

import com.alico.loanpaymentservice.outbox.events.infrastructure.adapter.persistence.entity.OutboxEventJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SpringDataOutboxEventRepository extends JpaRepository<OutboxEventJpaEntity, Long> {
}
