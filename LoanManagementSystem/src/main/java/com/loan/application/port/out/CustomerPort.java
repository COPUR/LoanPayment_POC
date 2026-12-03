package com.loan.application.port.out;

import com.loan.domain.entity.Customer;
import java.util.Optional;

public interface CustomerPort {
    Optional<Customer> findById(Long id);
    Customer save(Customer customer);
}
