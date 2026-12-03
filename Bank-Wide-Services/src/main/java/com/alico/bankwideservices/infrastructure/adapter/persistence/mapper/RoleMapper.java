package com.alico.bankwideservices.infrastructure.adapter.persistence.mapper;

import com.alico.bankwideservices.domain.model.Role;
import com.alico.bankwideservices.infrastructure.adapter.persistence.entity.RoleJpaEntity;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface RoleMapper {
    Role toDomain(RoleJpaEntity entity);
    RoleJpaEntity toEntity(Role domain);
}
