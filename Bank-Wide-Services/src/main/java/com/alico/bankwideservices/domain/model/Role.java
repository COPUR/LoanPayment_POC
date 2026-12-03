package com.alico.bankwideservices.domain.model;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class Role {

        private Long id;

    // e.g. "admin", "sudo", "customer"
    // This is a unique role name
        private String roleName;
}
