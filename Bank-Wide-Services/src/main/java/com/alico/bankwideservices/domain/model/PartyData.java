package com.alico.bankwideservices.domain.model;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
public class PartyData {

        private Long id;

    private String username;
    private String deviceId;
    private String deviceType;
    private String ipAddress;
    private LocalDateTime lastSeen;
}