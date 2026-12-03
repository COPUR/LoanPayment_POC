package com.alico.bankwideservices.repository;

import com.alico.bankwideservices.entity.oidc.ApiResourceEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ApiResourceRepository extends JpaRepository<ApiResourceEntity, Long> {
    // for unique path+method combos
    Optional<ApiResourceEntity> findByHttpMethodAndPath(String method, String path);
}