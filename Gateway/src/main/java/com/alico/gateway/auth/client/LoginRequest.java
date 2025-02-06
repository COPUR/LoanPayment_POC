package com.alico.gateway.auth.client;

import lombok.Data;

@Data
public class LoginRequest {
    private String username;
    private String password;
}