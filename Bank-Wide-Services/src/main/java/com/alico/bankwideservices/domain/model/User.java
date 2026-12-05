package com.alico.bankwideservices.domain.model;

import lombok.Getter;
import lombok.Setter;

import java.util.HashSet;
import java.util.Set;

/**
 * A user object referencing standard OpenID claims like sub (subject = userId).
 */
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

    private Set<Role> roles = new HashSet<>();
}