package com.alico.loanservice.outbox.events.infrastructure.adapter.persistence.adapter;

import com.alico.loanservice.outbox.events.domain.model.OutboxLoanEvent;
import com.alico.loanservice.outbox.events.domain.port.out.OutboxLoanEventRepositoryPort;
import com.alico.loanservice.outbox.events.infrastructure.adapter.persistence.entity.OutboxLoanEventJpaEntity;
import com.alico.loanservice.outbox.events.infrastructure.adapter.persistence.mapper.OutboxLoanEventMapper;
import com.alico.loanservice.outbox.events.infrastructure.adapter.persistence.repository.SpringDataOutboxLoanEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class OutboxLoanEventPersistenceAdapter implements OutboxLoanEventRepositoryPort {

    private final SpringDataOutboxLoanEventRepository repository;
    private final OutboxLoanEventMapper mapper;

    @Override
    public OutboxLoanEvent save(OutboxLoanEvent domain) {
        OutboxLoanEventJpaEntity entity = mapper.toEntity(domain);
        return mapper.toDomain(repository.save(entity));
    }

    @Override
    public Optional<OutboxLoanEvent> findById(Long id) {
        return repository.findById(id).map(mapper::toDomain);
    }

    @Override
    public void deleteById(Long id) {
        repository.deleteById(id);
    }
}
