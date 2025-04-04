package com.alico.bankwideservices.repository;

import com.alico.bankwideservices.entity.oidc.UserEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface UserRepository extends JpaRepository<UserEntity, Long> {
    Optional<UserEntity> findByPreferredUsername(String username);

    Optional<UserEntity> findBySub(String sub);

    @Query("SELECT u FROM UserEntity u WHERE u.email = :email")
    Optional<UserEntity> findByEmail(@Param("email") String email);

    @Query("SELECT COUNT(u) > 0 FROM UserEntity u JOIN u.roles r WHERE u.sub = :sub AND r.roleName = :roleName")
    boolean hasRole(@Param("sub") String sub, @Param("roleName") String roleName);
}