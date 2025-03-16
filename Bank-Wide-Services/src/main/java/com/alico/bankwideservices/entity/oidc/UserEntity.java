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

/**
 * An OIDC user entity incorporating standard OpenID Connect claims.
 * @see <a href="https://openid.net/specs/openid-connect-core-1_0.html#StandardClaims">OIDC Standard Claims</a>
 */
@Entity
@Getter
@Setter
@Table(name = "oidc_users")
@EntityListeners(AuditingEntityListener.class)
public class UserEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // OIDC mandatory claim "sub" - unique user identifier
    @Column(nullable = false, unique = true)
    private String sub;  // e.g. "user-12345"

    // Standard OIDC claims
    @Column(unique = true)
    private String preferredUsername;
    private String name;
    private String givenName;
    private String familyName;
    private String email;
    private boolean emailVerified;
    private String picture;
    private String locale;

    @Column(length = 2048)
    private String profile;

    // Security fields
    private String passwordHash;
    private boolean killSwitchEnabled = false;
    private int failedLoginAttempts = 0;
    private Instant lockedUntil;
    private boolean mfaEnabled = false;
    private String mfaSecret;

    // Auditing fields
    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;

    @CreatedBy
    private String createdBy;

    @LastModifiedBy
    private String modifiedBy;

    // OIDC Roles mapping
    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(
            name = "oidc_user_roles",
            joinColumns = @JoinColumn(name="oidc_user_id"),
            inverseJoinColumns = @JoinColumn(name="oidc_role_id")
    )
    private Set<RoleEntity> roles = new HashSet<>();
}