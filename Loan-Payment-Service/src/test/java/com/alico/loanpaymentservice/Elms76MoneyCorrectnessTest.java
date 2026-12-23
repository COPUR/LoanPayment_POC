package com.alico.loanpaymentservice;

import com.alico.loanpaymentservice.dto.SubmitPaymentRequestDto;
import com.alico.loanpaymentservice.dto.SubmitPaymentResponseDto;
import com.alico.loanpaymentservice.entity.LoanPaymentArrangement;
import com.alico.loanpaymentservice.entity.LoanPaymentTx;
import com.alico.loanpaymentservice.outbox.events.OutboxEvent;
import com.alico.loanpaymentservice.outbox.repo.OutboxEventRepository;
import com.alico.loanpaymentservice.repository.LoanPaymentArrangementRepository;
import com.alico.loanpaymentservice.repository.LoanPaymentTxRepository;
import com.alico.loanpaymentservice.service.LoanPaymentService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.security.core.authority.SimpleGrantedAuthority;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Elms76MoneyCorrectnessTest extends AbstractPostgresTest {

    @Autowired
    private LoanPaymentService paymentService;
    @Autowired
    private LoanPaymentArrangementRepository arrangementRepo;
    @Autowired
    private LoanPaymentTxRepository txRepo;
    @Autowired
    private OutboxEventRepository outboxRepo;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        outboxRepo.deleteAll();
        txRepo.deleteAll();
        arrangementRepo.deleteAll();
    }

    @Test
    void overpaymentCapsRemainingAtZeroAndFollowOnPaymentGoesPureSuspenseWithoutLoanUpdateOutbox() throws Exception {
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
        assertEquals(0, response.getUpdatedRemainingAmount().compareTo(BigDecimal.ZERO));
        assertEquals(0, response.getAppliedAmount().compareTo(new BigDecimal("500.00")));
        assertEquals(0, response.getUnappliedSuspenseAmount().compareTo(new BigDecimal("150.00")));

        LoanPaymentTx persistedTx = txRepo.findById(Long.parseLong(response.getTransactionId())).orElseThrow();
        assertEquals(0, persistedTx.getAppliedAmount().compareTo(new BigDecimal("500.00")));
        assertEquals(0, persistedTx.getSuspenseAmount().compareTo(new BigDecimal("150.00")));

        List<OutboxEvent> firstEvents = outboxRepo.findAll();
        assertEquals(2, firstEvents.size());
        OutboxEvent loanUpdate = firstEvents.stream()
                .filter(e -> "LOAN_UPDATE".equals(e.getAggregateType()))
                .findFirst()
                .orElseThrow();
        JsonNode loanJson = objectMapper.readTree(loanUpdate.getPayloadJson());
        assertEquals(0, loanJson.get("paidAmount").decimalValue().compareTo(new BigDecimal("500.00")));

        // Second pure-suspense payment on settled arrangement (remainingAmount == 0.00) must NOT emit LOAN_UPDATE
        SubmitPaymentRequestDto followOn = new SubmitPaymentRequestDto();
        followOn.setArrangementUUID("arr-overpay-1");
        followOn.setPayAmount(new BigDecimal("100.00"));
        followOn.setPaymentDate(LocalDateTime.now());

        SubmitPaymentResponseDto followResp = paymentService.submitPayment(followOn);
        assertEquals(0, followResp.getAppliedAmount().compareTo(BigDecimal.ZERO));
        assertEquals(0, followResp.getUnappliedSuspenseAmount().compareTo(new BigDecimal("250.00")));

        long loanUpdateCount = outboxRepo.findAll().stream()
                .filter(e -> "LOAN_UPDATE".equals(e.getAggregateType()))
                .count();
        assertEquals(1L, loanUpdateCount, "Pure-suspense payment must not emit a zero-amount LOAN_UPDATE event");
    }

    @Test
    void idempotencyKeyEnforcesBearerAuthReplaysSameTxAndRejectsMismatchesWith409() throws Exception {
        LoanPaymentArrangement arrangement = new LoanPaymentArrangement();
        arrangement.setArrangementUUID("arr-idem-1");
        arrangement.setLoanAgreementUUID("loan-idem-1");
        arrangement.setTotalAmount(new BigDecimal("5000.00"));
        arrangement.setExpectedPaymentDate(LocalDateTime.now().plusDays(10));
        arrangementRepo.save(arrangement);

        String body = "{\"arrangementUUID\":\"arr-idem-1\",\"payAmount\":250.00,\"paymentDate\":\"2026-12-23T10:00:00\"}";

        // Unauthenticated and non-Bearer credentials must be rejected with 401
        mockMvc.perform(post("/api/v1/payment/loan/submit-payment")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/payment/loan/submit-payment")
                        .header("Authorization", "DPoP unsupported-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized());

        // Initial authenticated call with Idempotency-Key
        mockMvc.perform(post("/api/v1/payment/loan/submit-payment")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .header("Idempotency-Key", "idem-key-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk());

        // Identical replay -> 200 without creating a second tx
        mockMvc.perform(post("/api/v1/payment/loan/submit-payment")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .header("Idempotency-Key", "idem-key-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk());
        assertEquals(1L, txRepo.count());

        LoanPaymentTx stored = txRepo.findByIdempotencyKey("idem-key-001").orElseThrow();
        assertNotNull(stored.getRequestFingerprint());
        assertEquals(0, stored.getAppliedAmount().compareTo(new BigDecimal("250.00")));

        // Mismatched amount -> 409 Conflict
        mockMvc.perform(post("/api/v1/payment/loan/submit-payment")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .header("Idempotency-Key", "idem-key-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"arrangementUUID\":\"arr-idem-1\",\"payAmount\":300.00,\"paymentDate\":\"2026-12-23T10:00:00\"}"))
                .andExpect(status().isConflict());

        // Mismatched currency/account -> 409 Conflict
        mockMvc.perform(post("/api/v1/payment/loan/submit-payment")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .header("Idempotency-Key", "idem-key-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"arrangementUUID\":\"arr-idem-1\",\"payAmount\":250.00,\"accountId\":\"ACCT-99\",\"currency\":\"EUR\",\"paymentDate\":\"2026-12-23T10:00:00\"}"))
                .andExpect(status().isConflict());

        // Mismatched paymentDate -> 409 Conflict
        mockMvc.perform(post("/api/v1/payment/loan/submit-payment")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .header("Idempotency-Key", "idem-key-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"arrangementUUID\":\"arr-idem-1\",\"payAmount\":250.00,\"paymentDate\":\"2027-01-15T10:00:00\"}"))
                .andExpect(status().isConflict());
    }
}
