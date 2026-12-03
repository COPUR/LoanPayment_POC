package com.alico.bankwideservices.infrastructure.adapter.persistence.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Getter
@Setter
@Table(name="party_device_usage")
public class PartyDataJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String username;
    private String deviceId;
    private String deviceType;
    private String ipAddress;
    private LocalDateTime lastSeen;
}