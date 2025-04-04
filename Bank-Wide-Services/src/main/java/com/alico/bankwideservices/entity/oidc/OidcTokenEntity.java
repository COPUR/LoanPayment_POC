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
import java.time.LocalDateTime;

/**
 * Enhanced OidcTokenEntity that combines features from both OidcTokenEntity
 * for unified token management across standard OIDC flows and custom API security.
 */
@Entity
@Getter
@Setter
@Table(name = "oidc_tokens", indexes = {
        @Index(name = "idx_token_id", columnList = "tokenId", unique = true),
        @Index(name = "idx_user_id", columnList = "user_id"),
        @Index(name = "idx_client_id", columnList = "client_id"),
        @Index(name = "idx_device_id", columnList = "deviceId"),
        @Index(name = "idx_access_token_hash", columnList = "accessTokenHash")
})
@EntityListeners(AuditingEntityListener.class)
public class OidcTokenEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Audit fields
    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;

    @CreatedBy
    private String createdBy;

    @LastModifiedBy
    private String modifiedBy;

    // Core token identity
    @Column(nullable = false, unique = true)
    private String tokenId;  // JWT 'jti' claim for uniqueness

    // Token values (hashed for security)
    @Column(length = 100)
    private String accessTokenHash;

    @Column(length = 100)
    private String refreshTokenHash;

    // Legacy token values (for backward compatibility)
    @Column(length = 4000)
    private String accessToken;

    @Column(length = 4000)
    private String refreshToken;

    // Token metadata
    @Column(nullable = false)
    private Instant issuedAt;

    @Column(nullable = false)
    private Instant accessTokenExpiresAt;

    private Instant refreshTokenExpiresAt;

    // Token type and status
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TokenType tokenType = TokenType.ACCESS_TOKEN;

    @Column(nullable = false)
    private boolean revoked = false;

    private Boolean killSwitch = false;

    // API quota management
    private Integer quota;  // Remaining API calls
    private LocalDateTime lastUsedAt;

    // OIDC standard fields
    @Column(length = 1000)
    private String scope;

    // Device security
    @Column(length = 100)
    private String deviceId;    // Device binding

    @Column(length = 50)
    private String deviceType;

    @Column(length = 50)
    private String ipAddress;

    @Column(length = 255)
    private String userAgent;

    // Relationships
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private UserEntity user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "client_id")
    private OidcClientEntity client;

    // Token type enum
    public enum TokenType {
        ACCESS_TOKEN,
        REFRESH_TOKEN,
        ID_TOKEN,
        AUTHORIZATION_CODE
    }

    // Utility method to check if token is expired
    public boolean isExpired() {
        return tokenType == TokenType.ACCESS_TOKEN ?
                Instant.now().isAfter(accessTokenExpiresAt) :
                Instant.now().isAfter(refreshTokenExpiresAt);
    }

    // Utility method to check if token can be used
    public boolean isValid() {
        return !isExpired() && !revoked && (killSwitch == null || !killSwitch);
    }

    // For legacy compatibility
    public String getUsername() {
        return user != null ? user.getPreferredUsername() : null;
    }

    public String getRole() {
        return user != null && !user.getRoles().isEmpty() ?
                user.getRoles().iterator().next().getRoleName() : null;
    }
}