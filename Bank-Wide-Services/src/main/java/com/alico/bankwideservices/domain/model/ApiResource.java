package com.alico.bankwideservices.domain.model;

import com.alico.bankwideservices.domain.model.RoleEntity;
import lombok.Getter;
import lombok.Setter;

import java.util.HashSet;
import java.util.Set;

@Getter
@Setter
public class ApiResource {

        private Long id;

    private String httpMethod; // e.g. GET, POST
    private String path;       // e.g. "/loan/{loanId}"
    private String resourceName; // optional

    // Roles that can access this API
    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(
            name = "role_api_mapping",
            joinColumns =             inverseJoinColumns =     )
    private Set<RoleEntity> allowedRoles = new HashSet<>();
}