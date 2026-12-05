package com.alico.loanservice.infrastructure.adapter.persistence.mapper;

import com.alico.loanservice.domain.model.LoanRedistribution;
import com.alico.loanservice.infrastructure.adapter.persistence.entity.LoanRedistributionJpaEntity;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring", uses = LoanAgreementMapper.class)
public interface LoanRedistributionMapper {
    LoanRedistribution toDomain(LoanRedistributionJpaEntity entity);
    LoanRedistributionJpaEntity toEntity(LoanRedistribution domain);
}
