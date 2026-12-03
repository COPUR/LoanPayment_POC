package com.alico.loanpaymentservice.outbox.events.infrastructure.adapter.persistence.mapper;

import com.alico.loanpaymentservice.outbox.events.domain.model.OutboxEvent;
import com.alico.loanpaymentservice.outbox.events.infrastructure.adapter.persistence.entity.OutboxEventJpaEntity;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface OutboxEventMapper {
    OutboxEvent toDomain(OutboxEventJpaEntity entity);
    OutboxEventJpaEntity toEntity(OutboxEvent domain);
}
