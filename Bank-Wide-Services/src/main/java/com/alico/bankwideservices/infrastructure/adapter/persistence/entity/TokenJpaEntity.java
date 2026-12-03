package com.alico.bankwideservices.infrastructure.adapter.persistence.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Getter
@Setter
@Table(name = "user_token")
public class TokenJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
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