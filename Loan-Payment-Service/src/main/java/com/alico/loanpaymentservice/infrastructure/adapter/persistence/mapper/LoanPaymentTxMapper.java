package com.alico.loanpaymentservice.infrastructure.adapter.persistence.mapper;

import com.alico.loanpaymentservice.domain.model.LoanPaymentTx;
import com.alico.loanpaymentservice.infrastructure.adapter.persistence.entity.LoanPaymentTxJpaEntity;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring", uses = LoanPaymentArrangementMapper.class)
public interface LoanPaymentTxMapper {
    LoanPaymentTx toDomain(LoanPaymentTxJpaEntity entity);
    LoanPaymentTxJpaEntity toEntity(LoanPaymentTx domain);
}
