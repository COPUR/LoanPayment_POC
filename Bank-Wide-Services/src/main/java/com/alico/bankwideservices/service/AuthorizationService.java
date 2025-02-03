package com.alico.bankwideservices.service;

import com.alico.bankwideservices.entity.oidc.ApiResourceEntity;
import com.alico.bankwideservices.entity.oidc.RoleEntity;
import com.alico.bankwideservices.repository.ApiResourceRepository;
import com.alico.bankwideservices.repository.RoleRepository;
import com.alico.bankwideservices.dto.ApiResourceRegisterRequest;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.Set;

@Service
public class AuthorizationService {

    private final ApiResourceRepository apiRepo;
    private final RoleRepository roleRepo;

    public AuthorizationService(ApiResourceRepository apiRepo, RoleRepository roleRepo) {
        this.apiRepo = apiRepo;
        this.roleRepo = roleRepo;
    }

    public void registerApiResource(ApiResourceRegisterRequest req) {
        // 1) Check if resource already exists
        apiRepo.findByHttpMethodAndPath(req.getHttpMethod(), req.getPath())
                .ifPresent(r -> {
                    throw new RuntimeException("Resource already registered");
                });

        // 2) Create new ApiResourceEntity
        ApiResourceEntity resource = new ApiResourceEntity();
        resource.setHttpMethod(req.getHttpMethod());
        resource.setPath(req.getPath());
        resource.setResourceName(req.getResourceName());

        // 3) For each roleName, find RoleEntity
        Set<RoleEntity> allowedRoles = new HashSet<>();
        for (String roleName : req.getRoleNames()) {
            RoleEntity role = roleRepo.findByRoleName(roleName)
                    .orElseThrow(() -> new RuntimeException("Role not found: " + roleName));
            allowedRoles.add(role);
        }
        resource.setAllowedRoles(allowedRoles);

        apiRepo.save(resource);
    }

    // ...
}