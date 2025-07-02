package com.alico.bankwideservices.service;

import com.alico.bankwideservices.entity.CustomerEntity;
import com.alico.bankwideservices.repository.CustomerRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CustomerServiceTest {

    @Mock
    private CustomerRepository customerRepository;

    @InjectMocks
    private CustomerService customerService;

    private CustomerEntity testCustomer;
    private final Long customerId = 1L;
    private final String name = "John";
    private final String surname = "Doe";

    @BeforeEach
    void setUp() {
        testCustomer = new CustomerEntity();
        testCustomer.setId(customerId);
        testCustomer.setName(name);
        testCustomer.setSurname(surname);
        testCustomer.setCreditLimit(new BigDecimal("1000.00"));
        testCustomer.setUsedCreditLimit(new BigDecimal("200.00"));
    }

    @Test
    void findById_shouldReturnCustomer_whenCustomerExists() {
        when(customerRepository.findById(customerId)).thenReturn(Optional.of(testCustomer));

        Optional<CustomerEntity> result = customerService.findById(customerId);

        assertTrue(result.isPresent());
        assertEquals(customerId, result.get().getId());
        assertEquals(name, result.get().getName());
        assertEquals(surname, result.get().getSurname());
    }

    @Test
    void findByNameAndSurname_shouldReturnCustomer_whenCustomerExists() {
        when(customerRepository.findByNameAndSurname(name, surname)).thenReturn(Optional.of(testCustomer));

        Optional<CustomerEntity> result = customerService.findByNameAndSurname(name, surname);

        assertTrue(result.isPresent());
        assertEquals(customerId, result.get().getId());
        assertEquals(name, result.get().getName());
        assertEquals(surname, result.get().getSurname());
    }

    @Test
    void findAllWithSufficientCredit_shouldReturnCustomers_withEnoughCredit() {
        BigDecimal amount = new BigDecimal("500.00");
        when(customerRepository.findAllWithAvailableCreditGreaterOrEqual(amount))
                .thenReturn(Arrays.asList(testCustomer));

        List<CustomerEntity> result = customerService.findAllWithSufficientCredit(amount);

        assertFalse(result.isEmpty());
        assertEquals(1, result.size());
        assertEquals(customerId, result.get(0).getId());
    }

    @Test
    void hasSufficientCredit_shouldReturnTrue_whenCustomerHasEnoughCredit() {
        BigDecimal amount = new BigDecimal("500.00");
        when(customerRepository.findById(customerId)).thenReturn(Optional.of(testCustomer));

        boolean result = customerService.hasSufficientCredit(customerId, amount);

        assertTrue(result);
    }

    @Test
    void hasSufficientCredit_shouldReturnFalse_whenCustomerDoesNotHaveEnoughCredit() {
        BigDecimal amount = new BigDecimal("1000.00");
        when(customerRepository.findById(customerId)).thenReturn(Optional.of(testCustomer));

        boolean result = customerService.hasSufficientCredit(customerId, amount);

        assertFalse(result);
    }

    @Test
    void hasSufficientCredit_shouldThrowException_whenCustomerNotFound() {
        BigDecimal amount = new BigDecimal("500.00");
        when(customerRepository.findById(customerId)).thenReturn(Optional.empty());

        assertThrows(IllegalArgumentException.class, () -> 
            customerService.hasSufficientCredit(customerId, amount)
        );
    }

    @Test
    void increaseUsedCredit_shouldUpdateCredit_whenCustomerHasEnoughCredit() {
        BigDecimal amount = new BigDecimal("300.00");
        BigDecimal expectedUsedCredit = new BigDecimal("500.00");
        
        when(customerRepository.findById(customerId)).thenReturn(Optional.of(testCustomer));
        when(customerRepository.save(any(CustomerEntity.class))).thenReturn(testCustomer);

        CustomerEntity result = customerService.increaseUsedCredit(customerId, amount);

        assertEquals(expectedUsedCredit, result.getUsedCreditLimit());
        verify(customerRepository).save(testCustomer);
    }

    @Test
    void increaseUsedCredit_shouldThrowException_whenCustomerDoesNotHaveEnoughCredit() {
        BigDecimal amount = new BigDecimal("1000.00");
        
        when(customerRepository.findById(customerId)).thenReturn(Optional.of(testCustomer));

        assertThrows(IllegalArgumentException.class, () -> 
            customerService.increaseUsedCredit(customerId, amount)
        );
        
        verify(customerRepository, never()).save(any(CustomerEntity.class));
    }

    @Test
    void decreaseUsedCredit_shouldUpdateCredit() {
        BigDecimal amount = new BigDecimal("100.00");
        BigDecimal expectedUsedCredit = new BigDecimal("100.00");
        
        when(customerRepository.findById(customerId)).thenReturn(Optional.of(testCustomer));
        when(customerRepository.save(any(CustomerEntity.class))).thenReturn(testCustomer);

        CustomerEntity result = customerService.decreaseUsedCredit(customerId, amount);

        assertEquals(expectedUsedCredit, result.getUsedCreditLimit());
        verify(customerRepository).save(testCustomer);
    }

    @Test
    void updateCreditLimit_shouldUpdateLimit_whenValidLimitProvided() {
        BigDecimal newLimit = new BigDecimal("2000.00");
        
        when(customerRepository.findById(customerId)).thenReturn(Optional.of(testCustomer));
        when(customerRepository.save(any(CustomerEntity.class))).thenReturn(testCustomer);

        CustomerEntity result = customerService.updateCreditLimit(customerId, newLimit);

        assertEquals(newLimit, result.getCreditLimit());
        verify(customerRepository).save(testCustomer);
    }

    @Test
    void updateCreditLimit_shouldThrowException_whenNegativeLimitProvided() {
        BigDecimal negativeLimit = new BigDecimal("-100.00");
        
        assertThrows(IllegalArgumentException.class, () -> 
            customerService.updateCreditLimit(customerId, negativeLimit)
        );
        
        verify(customerRepository, never()).save(any(CustomerEntity.class));
    }
}