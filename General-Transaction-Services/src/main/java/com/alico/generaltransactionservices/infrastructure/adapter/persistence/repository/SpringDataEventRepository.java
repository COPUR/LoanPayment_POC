package com.alico.generaltransactionservices.infrastructure.adapter.persistence.repository;

import com.alico.generaltransactionservices.infrastructure.adapter.persistence.entity.EventJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SpringDataEventRepository extends JpaRepository<EventJpaEntity, Long> {
    List<EventJpaEntity> findByStatus(String status);
}