package com.alico.bankwideservices.repository;

import com.alico.bankwideservices.entity.oidc.UserEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface UserRepository extends JpaRepository<UserEntity, Long> {
    Optional<UserEntity> findByUsername(String username);
    Optional<UserEntity> findBySub(String sub);
}
