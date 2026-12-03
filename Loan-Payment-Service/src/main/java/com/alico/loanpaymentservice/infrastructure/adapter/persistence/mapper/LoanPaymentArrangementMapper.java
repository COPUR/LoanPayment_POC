package com.alico.loanpaymentservice.infrastructure.adapter.persistence.mapper;

import com.alico.loanpaymentservice.domain.model.LoanPaymentArrangement;
import com.alico.loanpaymentservice.infrastructure.adapter.persistence.entity.LoanPaymentArrangementJpaEntity;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface LoanPaymentArrangementMapper {
    LoanPaymentArrangement toDomain(LoanPaymentArrangementJpaEntity entity);
    LoanPaymentArrangementJpaEntity toEntity(LoanPaymentArrangement domain);
}
