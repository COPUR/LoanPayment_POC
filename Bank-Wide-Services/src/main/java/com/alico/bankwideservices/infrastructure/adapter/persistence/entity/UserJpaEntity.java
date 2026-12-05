package com.alico.bankwideservices.infrastructure.adapter.persistence.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.util.HashSet;
import java.util.Set;

/// 
/// A user object referencing standard OpenID claims like sub (subject = userId).
///  
@Entity
@Getter
@Setter
@Table(name = "users")
public class UserJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // OIDC claim "sub" - unique user identifier
    @Column(unique = true)
    private String sub;  // e.g. "user-12345"

    @Column(unique = true)
    private String username;
    private String profile;
    private String passwordHash;
    private boolean killSwitchEnabled = false;

    // Typically store user roles in a join table or a one-to-many, but here we do many-to-many
    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(
            name = "user_roles",
            joinColumns = @JoinColumn(name="user_id"),
            inverseJoinColumns = @JoinColumn(name="role_id")
    )
    private Set<RoleJpaEntity> roles = new HashSet<>();


}