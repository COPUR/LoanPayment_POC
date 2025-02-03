package com.alico.bankwideservices.dto;

import lombok.Getter;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
public class ApiResourceRegisterRequest {
    private String httpMethod;
    private String path;
    private List<String> roleNames; // e.g. ["admin", "sudo"]
    private String resourceName;
}