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

@Entity
@Getter
@Setter
@Table(name = "oidc_tokens")
@EntityListeners(AuditingEntityListener.class)
public class OidcTokenEntity {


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
    private String tokenId;
    
    @Column(length = 4000)
    private String accessToken;
    
    @Column(length = 4000)
    private String refreshToken;
    
    @ManyToOne
    @JoinColumn(name = "user_id")
    private UserEntity user;
    
    @ManyToOne
    @JoinColumn(name = "client_id")
    private OidcClientEntity client;
    
    @Column(length = 1000)
    private String scope;
    
    private Instant issuedAt;
    private Instant accessTokenExpiresAt;
    private Instant refreshTokenExpiresAt;
    
    private boolean revoked = false;
}