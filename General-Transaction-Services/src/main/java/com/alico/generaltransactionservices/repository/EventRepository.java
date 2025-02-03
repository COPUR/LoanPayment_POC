package com.alico.generaltransactionservices.repository;

import com.alico.generaltransactionservices.entity.EventEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EventRepository extends JpaRepository<EventEntity, Long> {
}