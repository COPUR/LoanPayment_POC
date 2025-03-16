package com.alico.bankwideservices.entity.oidc;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

@Entity
@Getter
@Setter
@Table(name = "oidc_scopes")
@EntityListeners(AuditingEntityListener.class)
public class OidcScopeEntity {
    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;

    @CreatedBy
    private String createdBy;

    @LastModifiedBy
    private String modifiedBy;
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @Column(nullable = false, unique = true)
    private String scopeName;  // e.g., "openid", "profile", "email"
    
    private String description;
    
    @ManyToMany(mappedBy = "scopes")
    private Set<OidcClientEntity> clients = new HashSet<>();
    
    private boolean defaultScope = false;
}