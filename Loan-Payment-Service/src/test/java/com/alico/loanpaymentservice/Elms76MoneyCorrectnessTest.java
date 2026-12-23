package com.alico.loanpaymentservice;

import com.alico.loanpaymentservice.controller.v1.LoanPaymentsController;
import com.alico.loanpaymentservice.dto.SubmitPaymentRequestDto;
import com.alico.loanpaymentservice.dto.SubmitPaymentResponseDto;
import com.alico.loanpaymentservice.entity.LoanPaymentArrangement;
import com.alico.loanpaymentservice.outbox.repo.OutboxEventRepository;
import com.alico.loanpaymentservice.repository.LoanPaymentArrangementRepository;
import com.alico.loanpaymentservice.repository.LoanPaymentTxRepository;
import com.alico.loanpaymentservice.service.LoanPaymentService;
import com.alico.loanpaymentservice.service.LoanPaymentThresholdService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
class Elms76MoneyCorrectnessTest {

    @Autowired
    private LoanPaymentService paymentService;
    @Autowired
    private LoanPaymentThresholdService thresholdService;
    @Autowired
    private LoanPaymentArrangementRepository arrangementRepo;
    @Autowired
    private LoanPaymentTxRepository txRepo;
    @Autowired
    private OutboxEventRepository outboxRepo;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        outboxRepo.deleteAll();
        txRepo.deleteAll();
        arrangementRepo.deleteAll();
        mockMvc = MockMvcBuilders.standaloneSetup(new LoanPaymentsController(paymentService, thresholdService)).build();
    }

    @Test
    void overpaymentCapsRemainingAtZeroAndNeverProducesNegativeBalance() {
        LoanPaymentArrangement arrangement = new LoanPaymentArrangement();
        arrangement.setArrangementUUID("arr-overpay-1");
        arrangement.setLoanAgreementUUID("loan-overpay-1");
        arrangement.setTotalAmount(new BigDecimal("500.00"));
        arrangement.setExpectedPaymentDate(LocalDateTime.now().plusDays(10));
        arrangementRepo.save(arrangement);

        SubmitPaymentRequestDto dto = new SubmitPaymentRequestDto();
        dto.setArrangementUUID("arr-overpay-1");
        dto.setPayAmount(new BigDecimal("650.00"));
        dto.setPaymentDate(LocalDateTime.now());

        SubmitPaymentResponseDto response = paymentService.submitPayment(dto);
        assertEquals(0, response.getUpdatedRemainingAmount().compareTo(BigDecimal.ZERO),
                "Remaining balance must never go negative on overpayment");
        assertEquals(0, response.getAppliedAmount().compareTo(new BigDecimal("500.00")),
                "Waterfall allocates only up to due 500.00");
        assertEquals(0, response.getUnappliedSuspenseAmount().compareTo(new BigDecimal("150.00")),
                "Excess 150.00 must be held as unapplied suspense");
        assertTrue(response.getUpdatedRemainingAmount().compareTo(BigDecimal.ZERO) >= 0);
    }

    @Test
    void idempotencyKeyReplaysSameTransactionAndRejectsMismatchedAmountWith409() throws Exception {
        LoanPaymentArrangement arrangement = new LoanPaymentArrangement();
        arrangement.setArrangementUUID("arr-idem-1");
        arrangement.setLoanAgreementUUID("loan-idem-1");
        arrangement.setTotalAmount(new BigDecimal("5000.00"));
        arrangement.setExpectedPaymentDate(LocalDateTime.now().plusDays(10));
        arrangementRepo.save(arrangement);

        mockMvc.perform(post("/api/v1/payment/loan/submit-payment")
                        .header("Idempotency-Key", "idem-key-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"arrangementUUID\":\"arr-idem-1\",\"payAmount\":250.00}"))
                .andExpect(status().isOk());

        // Identical replay -> 200 without creating a second tx
        mockMvc.perform(post("/api/v1/payment/loan/submit-payment")
                        .header("Idempotency-Key", "idem-key-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"arrangementUUID\":\"arr-idem-1\",\"payAmount\":250.00}"))
                .andExpect(status().isOk());
        assertEquals(1L, txRepo.count(), "Idempotent replay must create exactly one transaction");

        // Mismatched amount under same Idempotency-Key -> 409 Conflict
        mockMvc.perform(post("/api/v1/payment/loan/submit-payment")
                        .header("Idempotency-Key", "idem-key-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"arrangementUUID\":\"arr-idem-1\",\"payAmount\":300.00}"))
                .andExpect(status().isConflict());

        // Mismatched currency/account under same Idempotency-Key -> 409 Conflict
        mockMvc.perform(post("/api/v1/payment/loan/submit-payment")
                        .header("Idempotency-Key", "idem-key-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"arrangementUUID\":\"arr-idem-1\",\"payAmount\":250.00,\"accountId\":\"ACCT-99\",\"currency\":\"EUR\"}"))
                .andExpect(status().isConflict());
    }
}
