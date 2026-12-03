package com.alico.loanservice.infrastructure.adapter.persistence.mapper;

import com.alico.loanservice.domain.model.LoanProduct;
import com.alico.loanservice.infrastructure.adapter.persistence.entity.LoanProductJpaEntity;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface LoanProductMapper {
    LoanProduct toDomain(LoanProductJpaEntity entity);
    LoanProductJpaEntity toEntity(LoanProduct domain);
}
