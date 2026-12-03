package com.alico.bankwideservices.domain.model;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
public class Token {

        private Long id;

    private String tokenId;     // jti claim
    private String username;
    private String role;
    private Integer quota;      // how many calls remain
    private Boolean killSwitch = false;
    private LocalDateTime createdAt;
    private LocalDateTime expiresAt;
    private LocalDateTime lastUsedAt;

    // Possibly store the raw token if needed, or just store jti
}