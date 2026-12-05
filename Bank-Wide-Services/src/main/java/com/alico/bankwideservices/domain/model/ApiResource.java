package com.alico.bankwideservices.domain.model;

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

    private Set<Role> allowedRoles = new HashSet<>();
}