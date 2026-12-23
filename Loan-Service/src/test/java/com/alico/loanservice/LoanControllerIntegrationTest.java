package com.alico.loanservice;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import org.springframework.security.core.authority.SimpleGrantedAuthority;

import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class LoanControllerIntegrationTest extends AbstractPostgresTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("POST /loan - should create a new loan and return 201")
    void testCreateLoan() throws Exception {
        String loanRequestJson = """
            {
              "agreementUUID": "test-agreement-root-1",
              "loanProductType": "PERSONAL",
              "interestRate": 5.5,
              "loanServiceFees": 50.0,
              "payeeCif": "CIF-001",
              "loanAmount": 10000.00,
              "installments": 12,
              "enumLoanAgreementStatus": "ACTIVE",
              "loanCurrency": "USD",
              "loanVersion": 0
            }
            """;

        mockMvc.perform(post("/loan")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_LOAN_OFFICER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loanRequestJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.loanAgreementDto.agreementUUID", is("test-agreement-root-1")));
    }

    @Test
    @DisplayName("GET /loan/{loanId} - should fetch loan details")
    void testGetLoanDetails() throws Exception {
        String loanRequestJson = """
            {
              "agreementUUID": "test-agreement-root-2",
              "loanProductType": "PERSONAL",
              "interestRate": 5.5,
              "loanServiceFees": 50.0,
              "payeeCif": "CIF-002",
              "loanAmount": 10000.00,
              "installments": 12,
              "enumLoanAgreementStatus": "ACTIVE",
              "loanCurrency": "USD",
              "loanVersion": 0
            }
            """;

        mockMvc.perform(post("/loan")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_LOAN_OFFICER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loanRequestJson))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/loan/{loanId}", "test-agreement-root-2")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .param("object", "agreement"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.loanAgreementDto.agreementUUID", is("test-agreement-root-2")));
    }
}
