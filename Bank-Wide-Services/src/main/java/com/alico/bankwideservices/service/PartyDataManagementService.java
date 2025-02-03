package com.alico.bankwideservices.service;

import com.alico.bankwideservices.entity.PartyDataEntity;
import com.alico.bankwideservices.repository.PartyDataRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
public class PartyDataManagementService {

    private final PartyDataRepository partyRepo;

    public PartyDataManagementService(PartyDataRepository partyRepo) {
        this.partyRepo = partyRepo;
    }

    public void recordPartyData(String username, String deviceId, String deviceType, String ipAddress) {
        PartyDataEntity data = new PartyDataEntity();
        data.setUsername(username);
        data.setDeviceId(deviceId);
        data.setDeviceType(deviceType);
        data.setIpAddress(ipAddress);
        data.setLastSeen(LocalDateTime.now());
        partyRepo.save(data);
    }
}