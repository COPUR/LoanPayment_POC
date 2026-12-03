package com.alico.bankwideservices.infrastructure.adapter.persistence.mapper;

import com.alico.bankwideservices.domain.model.PartyData;
import com.alico.bankwideservices.infrastructure.adapter.persistence.entity.PartyDataJpaEntity;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface PartyDataMapper {
    PartyData toDomain(PartyDataJpaEntity entity);
    PartyDataJpaEntity toEntity(PartyData domain);
}
