package com.alico.bankwideservices.service;

import com.alico.bankwideservices.entity.CustomerEntity;
import com.alico.bankwideservices.repository.CustomerRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/**
 * Service for managing customer data and credit validation logic.
 */
@Service
public class CustomerService {

    private final CustomerRepository customerRepository;

    @Autowired
    public CustomerService(CustomerRepository customerRepository) {
        this.customerRepository = customerRepository;
    }

    /**
     * Find a customer by ID.
     *
     * @param id the customer ID
     * @return the customer if found
     */
    public Optional<CustomerEntity> findById(Long id) {
        return customerRepository.findById(id);
    }

    /**
     * Find a customer by name and surname.
     *
     * @param name the customer's name
     * @param surname the customer's surname
     * @return the customer if found
     */
    public Optional<CustomerEntity> findByNameAndSurname(String name, String surname) {
        return customerRepository.findByNameAndSurname(name, surname);
    }

    /**
     * Find all customers with available credit greater than or equal to the specified amount.
     *
     * @param amount the minimum available credit amount
     * @return list of customers with sufficient available credit
     */
    public List<CustomerEntity> findAllWithSufficientCredit(BigDecimal amount) {
        return (List<CustomerEntity>) customerRepository.findAllWithAvailableCreditGreaterOrEqual(amount);
    }

    /**
     * Save a customer entity.
     *
     * @param customer the customer to save
     * @return the saved customer
     */
    @Transactional
    public CustomerEntity save(CustomerEntity customer) {
        return customerRepository.save(customer);
    }

    /**
     * Check if a customer has sufficient available credit for a specified amount.
     *
     * @param customerId the customer ID
     * @param amount the amount to check
     * @return true if the customer has sufficient credit, false otherwise
     * @throws IllegalArgumentException if the customer is not found
     */
    public boolean hasSufficientCredit(Long customerId, BigDecimal amount) {
        CustomerEntity customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new IllegalArgumentException("Customer not found with ID: " + customerId));
        
        return customer.getAvailableCredit().compareTo(amount) >= 0;
    }

    /**
     * Increase a customer's used credit amount.
     *
     * @param customerId the customer ID
     * @param amount the amount to increase
     * @return the updated customer entity
     * @throws IllegalArgumentException if the customer is not found or has insufficient credit
     */
    @Transactional
    public CustomerEntity increaseUsedCredit(Long customerId, BigDecimal amount) {
        CustomerEntity customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new IllegalArgumentException("Customer not found with ID: " + customerId));
        
        if (customer.getAvailableCredit().compareTo(amount) < 0) {
            throw new IllegalArgumentException("Insufficient credit available for customer ID: " + customerId);
        }
        
        customer.increaseUsedCredit(amount);
        return customerRepository.save(customer);
    }

    /**
     * Decrease a customer's used credit amount.
     *
     * @param customerId the customer ID
     * @param amount the amount to decrease
     * @return the updated customer entity
     * @throws IllegalArgumentException if the customer is not found
     */
    @Transactional
    public CustomerEntity decreaseUsedCredit(Long customerId, BigDecimal amount) {
        CustomerEntity customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new IllegalArgumentException("Customer not found with ID: " + customerId));
        
        customer.decreaseUsedCredit(amount);
        return customerRepository.save(customer);
    }

    /**
     * Update a customer's credit limit.
     *
     * @param customerId the customer ID
     * @param newCreditLimit the new credit limit
     * @return the updated customer entity
     * @throws IllegalArgumentException if the customer is not found or the new limit is invalid
     */
    @Transactional
    public CustomerEntity updateCreditLimit(Long customerId, BigDecimal newCreditLimit) {
        if (newCreditLimit == null || newCreditLimit.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Credit limit cannot be negative");
        }
        
        CustomerEntity customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new IllegalArgumentException("Customer not found with ID: " + customerId));
        
        customer.setCreditLimit(newCreditLimit);
        return customerRepository.save(customer);
    }
}