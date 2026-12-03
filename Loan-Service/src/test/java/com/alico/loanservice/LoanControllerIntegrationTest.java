package com.alico.loanservice;

import com.alico.loanservice.dto.LoanRequestDto;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/// 
/// Tests the REST layer by spinning up the Spring context, but using an in-memory DB (H2).
///  
@SpringBootTest
@AutoConfigureMockMvc
class LoanControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("POST /loan - should create a new loan and return 201")
    void testCreateLoan() throws Exception {
        // Example JSON
        String loanRequestJson = """
            {
              "agreementUUID": "test-agreement-1234",
              "loanProductType": "PERSONAL",
              "interestRate": 5.5,
              "loanServiceFees": 50.0,
              "monetaryAmount": 10000.00,
              "installments": 12
            }
            """;

        mockMvc.perform(post("/loan")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loanRequestJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.agreement.agreementUUID", is("test-agreement-1234")));
    }

    @Test
    @DisplayName("GET /loan/{loanId} - should fetch loan details")
    void testGetLoanDetails() throws Exception {
        // Suppose we have a loan with ID "test-agreement-1234" created previously
        mockMvc.perform(get("/loan/{loanId}", "test-agreement-1234")
                        .param("object", "agreement"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.agreement.agreementUUID", is("test-agreement-1234")));
    }
}