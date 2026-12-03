package com.alico.bankwideservices.infrastructure.adapter.persistence.entity;

import com.alico.bankwideservices.infrastructure.adapter.persistence.entity.RoleEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.util.HashSet;
import java.util.Set;

@Entity
@Getter
@Setter
@Table(name="api_resources")
public class ApiResourceJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String httpMethod; // e.g. GET, POST
    private String path;       // e.g. "/loan/{loanId}"
    private String resourceName; // optional

    // Roles that can access this API
    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(
            name = "role_api_mapping",
            joinColumns = @JoinColumn(name="api_id"),
            inverseJoinColumns = @JoinColumn(name="role_id")
    )
    private Set<RoleEntity> allowedRoles = new HashSet<>();
}