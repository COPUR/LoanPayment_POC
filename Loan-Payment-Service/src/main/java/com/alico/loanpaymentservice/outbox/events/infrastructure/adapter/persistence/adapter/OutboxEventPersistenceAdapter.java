package com.alico.loanpaymentservice.outbox.events.infrastructure.adapter.persistence.adapter;

import com.alico.loanpaymentservice.outbox.events.domain.model.OutboxEvent;
import com.alico.loanpaymentservice.outbox.events.domain.port.out.OutboxEventRepositoryPort;
import com.alico.loanpaymentservice.outbox.events.infrastructure.adapter.persistence.entity.OutboxEventJpaEntity;
import com.alico.loanpaymentservice.outbox.events.infrastructure.adapter.persistence.mapper.OutboxEventMapper;
import com.alico.loanpaymentservice.outbox.events.infrastructure.adapter.persistence.repository.SpringDataOutboxEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class OutboxEventPersistenceAdapter implements OutboxEventRepositoryPort {

    private final SpringDataOutboxEventRepository repository;
    private final OutboxEventMapper mapper;

    @Override
    public OutboxEvent save(OutboxEvent domain) {
        OutboxEventJpaEntity entity = mapper.toEntity(domain);
        return mapper.toDomain(repository.save(entity));
    }

    @Override
    public Optional<OutboxEvent> findById(Long id) {
        return repository.findById(id).map(mapper::toDomain);
    }

    @Override
    public void deleteById(Long id) {
        repository.deleteById(id);
    }
}
