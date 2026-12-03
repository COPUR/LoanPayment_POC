package com.loan.infrastructure.config;

import com.loan.infrastructure.adapter.persistence.entity.CustomerJpaEntity;
import com.loan.infrastructure.adapter.persistence.repository.CustomerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
@RequiredArgsConstructor
public class DatabaseSeeder implements CommandLineRunner {

    private final CustomerRepository customerRepository;

    @Override
    public void run(String... args) throws Exception {
        if (customerRepository.count() == 0) {
            customerRepository.save(CustomerJpaEntity.builder()
                    .name("Alice")
                    .surname("Smith")
                    .creditLimit(new BigDecimal("100000.00"))
                    .usedCreditLimit(BigDecimal.ZERO)
                    .build());
        }
    }
}
