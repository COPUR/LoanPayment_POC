package com.alico.gateway.auth.client;


import lombok.Data;

@Data
public class RegisterResponse {
    private Long userId;
    private String message;
    // or whatever your AuthController returns
}
