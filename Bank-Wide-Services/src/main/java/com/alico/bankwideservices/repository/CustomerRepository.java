package com.alico.bankwideservices.repository;

import com.alico.bankwideservices.entity.CustomerEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.math.BigDecimal;
import java.util.Optional;

public interface CustomerRepository extends JpaRepository<CustomerEntity, Long> {

    Optional<CustomerEntity> findByNameAndSurname(String name, String surname);

    @Query("""
           SELECT c
           FROM CustomerEntity c
           WHERE (c.creditLimit - c.usedCreditLimit) >= :amount
           """)
    Iterable<CustomerEntity> findAllWithAvailableCreditGreaterOrEqual(BigDecimal amount);
}