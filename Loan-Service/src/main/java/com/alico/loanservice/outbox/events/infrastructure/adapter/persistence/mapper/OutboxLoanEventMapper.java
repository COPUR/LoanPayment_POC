package com.alico.loanservice.outbox.events.infrastructure.adapter.persistence.mapper;

import com.alico.loanservice.outbox.events.domain.model.OutboxLoanEvent;
import com.alico.loanservice.outbox.events.infrastructure.adapter.persistence.entity.OutboxLoanEventJpaEntity;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface OutboxLoanEventMapper {
    OutboxLoanEvent toDomain(OutboxLoanEventJpaEntity entity);
    OutboxLoanEventJpaEntity toEntity(OutboxLoanEvent domain);
}
