package com.alico.bankwideservices.infrastructure.adapter.persistence.mapper;

import com.alico.bankwideservices.domain.model.Token;
import com.alico.bankwideservices.infrastructure.adapter.persistence.entity.TokenJpaEntity;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface TokenMapper {
    Token toDomain(TokenJpaEntity entity);
    TokenJpaEntity toEntity(Token domain);
}
