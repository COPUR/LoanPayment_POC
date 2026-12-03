package com.alico.bankwideservices.repository;

import com.alico.bankwideservices.entity.PartyDataEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PartyDataRepository extends JpaRepository<PartyDataEntity, Long> {
}