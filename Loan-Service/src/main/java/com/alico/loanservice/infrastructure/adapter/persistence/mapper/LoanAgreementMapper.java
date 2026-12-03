package com.alico.loanservice.infrastructure.adapter.persistence.mapper;

import com.alico.loanservice.domain.model.LoanAgreement;
import com.alico.loanservice.infrastructure.adapter.persistence.entity.LoanAgreementJpaEntity;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface LoanAgreementMapper {
    LoanAgreement toDomain(LoanAgreementJpaEntity entity);
    LoanAgreementJpaEntity toEntity(LoanAgreement domain);
}
