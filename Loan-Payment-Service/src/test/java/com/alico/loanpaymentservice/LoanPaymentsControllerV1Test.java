package com.alico.loanpaymentservice;

import com.alico.loanpaymentservice.controller.v1.LoanPaymentsController;
import com.alico.loanpaymentservice.dto.SubmitPaymentResponseDto;
import com.alico.loanpaymentservice.entity.LoanPaymentArrangement;
import com.alico.loanpaymentservice.service.LoanPaymentService;
import com.alico.loanpaymentservice.service.LoanPaymentThresholdService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class LoanPaymentsControllerV1Test {

    private LoanPaymentService paymentService;
    private LoanPaymentThresholdService thresholdService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        paymentService = mock(LoanPaymentService.class);
        thresholdService = mock(LoanPaymentThresholdService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new LoanPaymentsController(paymentService, thresholdService)).build();
    }

    @Test
    void createGetUpdateAndSubmitPaymentEndpoints() throws Exception {
        LoanPaymentArrangement arr = new LoanPaymentArrangement();
        arr.setArrangementUUID("arr-100");
        arr.setLoanAgreementUUID("loan-100");
        arr.setTotalAmount(BigDecimal.valueOf(500));
        arr.setRemainingAmount(BigDecimal.valueOf(500));
        arr.setPaidAmount(BigDecimal.ZERO);
        arr.setInstallmentSize(5);
        arr.setArrangementVersion(1L);
        arr.setExpectedPaymentDate(LocalDateTime.of(2027, 1, 10, 0, 0));

        when(thresholdService.getThresholdValue("MAX_LOANPAYMENT_TOTAL", "DEFAULT_PRODUCT")).thenReturn("10000");
        when(paymentService.createArrangement(any())).thenReturn(arr);
        when(paymentService.getArrangement("arr-100")).thenReturn(arr);
        when(paymentService.updateArrangement(eq("arr-100"), any())).thenReturn(arr);

        mockMvc.perform(post("/api/v1/payment/loan/arrangement")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"loanAgreementUUID\":\"loan-100\",\"totalAmount\":500,\"installmentSize\":5}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.arrangementUUID").value("arr-100"));

        mockMvc.perform(get("/api/v1/payment/loan/arrangement/arr-100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.loanAgreementUUID").value("loan-100"));

        mockMvc.perform(put("/api/v1/payment/loan/arrangement/arr-100")
                        .header("If-Match", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"totalAmount\":600,\"installmentSize\":6}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.arrangementUUID").value("arr-100"));

        when(thresholdService.getThresholdValue("MAX_ONE_TIME_PAY", "DEFAULT_PRODUCT")).thenReturn("2000");
        SubmitPaymentResponseDto payResp = SubmitPaymentResponseDto.builder()
                .transactionId("tx-1")
                .arrangementUUID("arr-100")
                .finalPaidAmount(BigDecimal.valueOf(100))
                .updatedRemainingAmount(BigDecimal.valueOf(400))
                .updatedArrangementVersion(2L)
                .build();
        when(paymentService.submitPayment(any())).thenReturn(payResp);

        mockMvc.perform(post("/api/v1/payment/loan/submit-payment")
                        .header("If-Match", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"arrangementUUID\":\"arr-100\",\"payAmount\":100}"))
                .andExpect(status().isOk())
                .andExpect(header().string("ETag", "2"))
                .andExpect(jsonPath("$.transactionId").value("tx-1"));
    }

    @Test
    void rejectsInvalidPayloadsAndThresholdBreachesWith400() throws Exception {
        when(thresholdService.getThresholdValue("MAX_LOANPAYMENT_TOTAL", "DEFAULT_PRODUCT")).thenReturn("100");
        when(thresholdService.getThresholdValue("MAX_ONE_TIME_PAY", "DEFAULT_PRODUCT")).thenReturn("50");

        mockMvc.perform(post("/api/v1/payment/loan/arrangement")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"loanAgreementUUID\":\"\",\"totalAmount\":500,\"installmentSize\":1}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/payment/loan/arrangement")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"loanAgreementUUID\":\"loan-1\",\"totalAmount\":-5,\"installmentSize\":1}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/payment/loan/arrangement")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"loanAgreementUUID\":\"loan-1\",\"totalAmount\":50,\"installmentSize\":0}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/payment/loan/arrangement")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"loanAgreementUUID\":\"loan-1\",\"totalAmount\":500,\"installmentSize\":2}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(put("/api/v1/payment/loan/arrangement/arr-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"totalAmount\":50}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(put("/api/v1/payment/loan/arrangement/arr-1")
                        .header("If-Match", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"totalAmount\":500}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/payment/loan/submit-payment")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"arrangementUUID\":\"\",\"payAmount\":10}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/payment/loan/submit-payment")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"arrangementUUID\":\"arr-1\",\"payAmount\":0}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/payment/loan/submit-payment")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"arrangementUUID\":\"arr-1\",\"payAmount\":100}"))
                .andExpect(status().isBadRequest());
    }
}
