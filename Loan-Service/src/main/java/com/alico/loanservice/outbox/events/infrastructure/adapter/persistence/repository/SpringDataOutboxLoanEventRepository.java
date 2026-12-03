package com.alico.loanservice.outbox.events.infrastructure.adapter.persistence.repository;

import com.alico.loanservice.outbox.events.infrastructure.adapter.persistence.entity.OutboxLoanEventJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SpringDataOutboxLoanEventRepository extends JpaRepository<OutboxLoanEventJpaEntity, Long> {
}
