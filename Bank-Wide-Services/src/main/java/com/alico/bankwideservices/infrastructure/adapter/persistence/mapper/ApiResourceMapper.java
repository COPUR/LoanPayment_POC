package com.alico.bankwideservices.infrastructure.adapter.persistence.mapper;

import com.alico.bankwideservices.domain.model.ApiResource;
import com.alico.bankwideservices.infrastructure.adapter.persistence.entity.ApiResourceJpaEntity;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring", uses = RoleMapper.class)
public interface ApiResourceMapper {
    ApiResource toDomain(ApiResourceJpaEntity entity);
    ApiResourceJpaEntity toEntity(ApiResource domain);
}
