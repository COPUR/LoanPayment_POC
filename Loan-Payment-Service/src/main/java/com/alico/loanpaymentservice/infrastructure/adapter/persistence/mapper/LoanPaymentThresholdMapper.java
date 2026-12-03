package com.alico.loanpaymentservice.infrastructure.adapter.persistence.mapper;

import com.alico.loanpaymentservice.domain.model.LoanPaymentThreshold;
import com.alico.loanpaymentservice.infrastructure.adapter.persistence.entity.LoanPaymentThresholdJpaEntity;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface LoanPaymentThresholdMapper {
    LoanPaymentThreshold toDomain(LoanPaymentThresholdJpaEntity entity);
    LoanPaymentThresholdJpaEntity toEntity(LoanPaymentThreshold domain);
}
