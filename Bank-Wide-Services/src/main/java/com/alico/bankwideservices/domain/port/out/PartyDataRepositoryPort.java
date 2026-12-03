package com.alico.bankwideservices.domain.port.out;

import com.alico.bankwideservices.domain.model.PartyData;

public interface PartyDataRepositoryPort {
    PartyData save(PartyData domain);
    java.util.Optional<PartyData> findById(Long id);
    void deleteById(Long id);
}
