package com.loan;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.loan.infrastructure.adapter.persistence.repository.CustomerRepository;
import com.loan.infrastructure.adapter.persistence.repository.LoanRepository;
import com.loan.infrastructure.adapter.web.dto.CreateLoanRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class LoanControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private LoanRepository loanRepository;

    @BeforeEach
    void setup() {
        loanRepository.deleteAll();
    }

    @Test
    void createLoan_WithValidXUserContext_Success() throws Exception {
        CreateLoanRequest request = new CreateLoanRequest();
        request.setCustomerId(1L);
        request.setAmount(new BigDecimal("10000"));
        request.setInterestRate(new BigDecimal("0.2"));
        request.setNumberOfInstallments(12);

        mockMvc.perform(post("/api/loans")
                .header("X-User-Context", "adminUser")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated());

        assertThat(loanRepository.findAll()).hasSize(1);
    }

    @Test
    void createLoan_MissingXUserContext_Unauthorized() throws Exception {
        CreateLoanRequest request = new CreateLoanRequest();
        request.setCustomerId(1L);
        request.setAmount(new BigDecimal("10000"));
        request.setInterestRate(new BigDecimal("0.2"));
        request.setNumberOfInstallments(12);

        mockMvc.perform(post("/api/loans")
                // Missing X-User-Context header!
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());
    }
}
