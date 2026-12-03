package com.alico.loanservice.outbox.events.domain.port.out;

import com.alico.loanservice.outbox.events.domain.model.OutboxLoanEvent;

public interface OutboxLoanEventRepositoryPort {
    OutboxLoanEvent save(OutboxLoanEvent domain);
    java.util.Optional<OutboxLoanEvent> findById(Long id);
    void deleteById(Long id);
}
