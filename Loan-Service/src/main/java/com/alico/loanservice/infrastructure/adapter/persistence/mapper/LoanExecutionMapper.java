package com.alico.loanservice.infrastructure.adapter.persistence.mapper;

import com.alico.loanservice.domain.model.LoanExecution;
import com.alico.loanservice.infrastructure.adapter.persistence.entity.LoanExecutionJpaEntity;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface LoanExecutionMapper {
    LoanExecution toDomain(LoanExecutionJpaEntity entity);
    LoanExecutionJpaEntity toEntity(LoanExecution domain);
}
