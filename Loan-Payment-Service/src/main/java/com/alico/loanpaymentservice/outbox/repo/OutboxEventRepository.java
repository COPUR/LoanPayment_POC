package com.alico.loanpaymentservice.outbox.repo;

import com.alico.loanpaymentservice.outbox.events.OutboxEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, Long> {

    List<OutboxEvent> findByPublishedFalse();
}