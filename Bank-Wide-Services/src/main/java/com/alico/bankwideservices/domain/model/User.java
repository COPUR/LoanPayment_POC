package com.alico.bankwideservices.domain.model;

import lombok.Getter;
import lombok.Setter;

import java.util.HashSet;
import java.util.Set;

/// 
/// A user object referencing standard OpenID claims like sub (subject = userId).
///  
@Getter
@Setter
public class User {

        private Long id;

    // OIDC claim "sub" - unique user identifier
        private String sub;  // e.g. "user-12345"

        private String username;
    private String profile;
    private String passwordHash;
    private boolean killSwitchEnabled = false;

    // Typically store user roles in a join table or a one-to-many, but here we do many-to-many
    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(
            name = "user_roles",
            joinColumns =             inverseJoinColumns =     )
    private Set<RoleEntity> roles = new HashSet<>();


}