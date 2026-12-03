package com.alico.gateway.auth.client;


import lombok.Data;

@Data
public class RegisterRequest {
    private String username;
    private String password;
    private String email;
    private boolean admin; // or any roles field
    // additional fields if your AuthController expects them
}