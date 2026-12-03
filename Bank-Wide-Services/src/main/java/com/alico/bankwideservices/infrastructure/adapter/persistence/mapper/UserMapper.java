package com.alico.bankwideservices.infrastructure.adapter.persistence.mapper;

import com.alico.bankwideservices.domain.model.User;
import com.alico.bankwideservices.infrastructure.adapter.persistence.entity.UserJpaEntity;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface UserMapper {
    User toDomain(UserJpaEntity entity);
    UserJpaEntity toEntity(User domain);
}
