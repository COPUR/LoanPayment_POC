package com.alico.loanpaymentservice.outbox.repo;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface OutboxEventRepository extends JpaRepository<com.alico.loanpayments.outbox.events.OutboxEvent, Long> {

    List<com.alico.loanpayments.outbox.events.OutboxEvent> findByPublishedFalse();
}