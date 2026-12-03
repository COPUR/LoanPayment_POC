package com.loan.infrastructure.adapter.persistence;

import com.loan.application.port.out.CustomerPort;
import com.loan.domain.entity.Customer;
import com.loan.infrastructure.adapter.persistence.entity.CustomerJpaEntity;
import com.loan.infrastructure.adapter.persistence.repository.CustomerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
@RequiredArgsConstructor
public class CustomerJpaAdapter implements CustomerPort {

    private final CustomerRepository customerRepository;

    @Override
    public Optional<Customer> findById(Long id) {
        return customerRepository.findById(id).map(this::toDomain);
    }

    @Override
    public Customer save(Customer customer) {
        CustomerJpaEntity entity = toEntity(customer);
        return toDomain(customerRepository.save(entity));
    }

    private Customer toDomain(CustomerJpaEntity entity) {
        return Customer.builder()
                .id(entity.getId())
                .name(entity.getName())
                .surname(entity.getSurname())
                .creditLimit(entity.getCreditLimit())
                .usedCreditLimit(entity.getUsedCreditLimit())
                .build();
    }

    private CustomerJpaEntity toEntity(Customer domain) {
        return CustomerJpaEntity.builder()
                .id(domain.getId())
                .name(domain.getName())
                .surname(domain.getSurname())
                .creditLimit(domain.getCreditLimit())
                .usedCreditLimit(domain.getUsedCreditLimit())
                .build();
    }
}
