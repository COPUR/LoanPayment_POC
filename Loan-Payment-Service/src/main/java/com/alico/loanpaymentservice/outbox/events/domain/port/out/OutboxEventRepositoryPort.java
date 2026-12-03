package com.alico.loanpaymentservice.outbox.events.domain.port.out;

import com.alico.loanpaymentservice.outbox.events.domain.model.OutboxEvent;

public interface OutboxEventRepositoryPort {
    OutboxEvent save(OutboxEvent domain);
    java.util.Optional<OutboxEvent> findById(Long id);
    void deleteById(Long id);
}
