package com.alico.loanservice;

import com.alico.loanservice.outbox.repo.OutboxEventRepository;
import com.alico.loanservice.repository.LoanAgreementRepository;
import com.alico.loanservice.repository.LoanExecutionRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Locked RED-first verification suite for ELMS-181 P0 Consumer Loan use cases:
 * UC1 (single-tranche disbursement), UC6 (fee-first exact waterfall), UC9 (partial waterfall),
 * UC10 (payment reversal), UC16 (Actual/365 EOD accrual), UC18 (grace-period payment),
 * UC19 + REF-LATE-ONCE (post-grace flat late fee assessed once), REF-IDEMP, REF-CCY, REF-CONC.
 */
@SpringBootTest
@AutoConfigureMockMvc
class Elms181P0LoanUseCasesLockedTest extends AbstractPostgresTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private LoanAgreementRepository agreementRepo;

    @Autowired
    private LoanExecutionRepository executionRepo;

    @Autowired
    private OutboxEventRepository outboxRepo;

    @BeforeEach
    void resetState() {
        outboxRepo.deleteAll();
    }

    @Test
    void uc1Uc6Uc9Uc10IdempotencyAndCurrencyInvariantsHoldEndToEnd() throws Exception {
        String loanId = "LN-ELMS181-UC1";
        createApprovedLoan(loanId, "10000.00", "12.00", 12, "USD");

        // UC1: Full single-tranche disbursement activates loan, creates 12 installments, emits LoanDisbursed
        mockMvc.perform(post("/api/v1/loan/{loanId}/disburse", loanId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_LOAN_OFFICER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "transactionReference": "DISB-LN-ELMS181-UC1",
                                  "settlementAccountId": "ACC-BORROWER-101",
                                  "disbursementDate": "2026-01-01",
                                  "firstDueDate": "2026-02-01"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.agreementUUID").value(loanId))
                .andExpect(jsonPath("$.lifecycleStatus").value("ACTIVE"))
                .andExpect(jsonPath("$.disbursedAmount").value(10000.00))
                .andExpect(jsonPath("$.outstandingPrincipal").value(10000.00))
                .andExpect(jsonPath("$.currency").value("USD"))
                .andExpect(jsonPath("$.installmentCount").value(12))
                .andExpect(jsonPath("$.outboxEventType").value("LoanDisbursed"));

        MvcResult instResult = mockMvc.perform(get("/api/v1/loan/{loanId}/installments", loanId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode installments = objectMapper.readTree(instResult.getResponse().getContentAsString());
        assertThat(installments.size()).isEqualTo(12);
        BigDecimal totalScheduledPrincipal = BigDecimal.ZERO;
        for (JsonNode inst : installments) {
            totalScheduledPrincipal = totalScheduledPrincipal.add(inst.get("principalDue").decimalValue());
        }
        assertThat(totalScheduledPrincipal).isEqualByComparingTo("10000.00");

        // Assess a 20.00 fee on installment #1 to exercise UC6 fee-first waterfall
        mockMvc.perform(post("/api/v1/loan/{loanId}/fees", loanId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_LOAN_OFFICER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"installmentNumber\":1,\"feeAmount\":20.00,\"reason\":\"servicing-fee\"}"))
                .andExpect(status().isOk());

        BigDecimal inst1Interest = installments.get(0).get("interestDue").decimalValue();
        BigDecimal inst1Principal = installments.get(0).get("principalDue").decimalValue();
        BigDecimal exactInst1Total = new BigDecimal("20.00").add(inst1Interest).add(inst1Principal);

        // REF-CCY: Cross-currency payment (EUR on USD loan) must be rejected with 400
        mockMvc.perform(post("/api/v1/loan/{loanId}/repayments", loanId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .header("Idempotency-Key", "PAY-CCY-ERR-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"transactionReference\":\"PAY-CCY-ERR-1\",\"amount\":" + exactInst1Total
                                + ",\"currency\":\"EUR\",\"paymentDate\":\"2026-02-01\"}"))
                .andExpect(status().isBadRequest());

        // UC6: Exact payment with fee-first waterfall (FEES -> INTEREST -> PRINCIPAL)
        String uc6Body = "{\"transactionReference\":\"PAY-UC6-1\",\"amount\":" + exactInst1Total
                + ",\"currency\":\"USD\",\"paymentDate\":\"2026-02-01\"}";
        mockMvc.perform(post("/api/v1/loan/{loanId}/repayments", loanId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .header("Idempotency-Key", "PAY-UC6-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(uc6Body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.feeAllocated").value(20.00))
                .andExpect(jsonPath("$.interestAllocated").value(inst1Interest.doubleValue()))
                .andExpect(jsonPath("$.principalAllocated").value(inst1Principal.doubleValue()))
                .andExpect(jsonPath("$.installmentStatus").value("PAID"))
                .andExpect(jsonPath("$.replayed").value(false));

        // REF-IDEMP: Identical replay returns original result without second ledger posting
        mockMvc.perform(post("/api/v1/loan/{loanId}/repayments", loanId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .header("Idempotency-Key", "PAY-UC6-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(uc6Body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.replayed").value(true))
                .andExpect(jsonPath("$.principalAllocated").value(inst1Principal.doubleValue()));

        // REF-IDEMP conflict: Reused key with different amount -> 409 Conflict
        mockMvc.perform(post("/api/v1/loan/{loanId}/repayments", loanId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .header("Idempotency-Key", "PAY-UC6-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"transactionReference\":\"PAY-UC6-1\",\"amount\":999.99,\"currency\":\"USD\",\"paymentDate\":\"2026-02-01\"}"))
                .andExpect(status().isConflict());

        // UC9: Partial payment on installment #2 settles interest before principal -> PARTIALLY_PAID
        BigDecimal inst2Interest = installments.get(1).get("interestDue").decimalValue();
        BigDecimal partialAmount = inst2Interest.add(new BigDecimal("150.00"));
        mockMvc.perform(post("/api/v1/loan/{loanId}/repayments", loanId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .header("Idempotency-Key", "PAY-UC9-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"transactionReference\":\"PAY-UC9-1\",\"amount\":" + partialAmount
                                + ",\"currency\":\"USD\",\"paymentDate\":\"2026-03-01\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.interestAllocated").value(inst2Interest.doubleValue()))
                .andExpect(jsonPath("$.principalAllocated").value(150.00))
                .andExpect(jsonPath("$.installmentStatus").value("PARTIALLY_PAID"));

        // UC10: Reversing PAY-UC6-1 restores installment #1 & principal with -REV suffix
        BigDecimal expectedPrincipalAfterReversal = new BigDecimal("10000.00").subtract(new BigDecimal("150.00"));
        mockMvc.perform(post("/api/v1/loan/{loanId}/repayments/{txRef}/reverse", loanId, "PAY-UC6-1")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_LOAN_OFFICER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"businessDate\":\"2026-02-03\",\"reason\":\"chargeback\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reversalReference").value("PAY-UC6-1-REV"))
                .andExpect(jsonPath("$.installmentStatus").value("SCHEDULED"))
                .andExpect(jsonPath("$.outstandingPrincipal").value(expectedPrincipalAfterReversal.doubleValue()))
                .andExpect(jsonPath("$.replayed").value(false));

        // Idempotent reversal replay does not double-restore
        mockMvc.perform(post("/api/v1/loan/{loanId}/repayments/{txRef}/reverse", loanId, "PAY-UC6-1")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_LOAN_OFFICER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"businessDate\":\"2026-02-03\",\"reason\":\"chargeback\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.replayed").value(true))
                .andExpect(jsonPath("$.outstandingPrincipal").value(expectedPrincipalAfterReversal.doubleValue()));
    }

    @Test
    void uc16AccrualUc18GraceUc19OverdueLateFeeOnceAndConcurrentRepaymentsHold() throws Exception {
        String loanId = "LN-ELMS181-EOD";
        createApprovedLoan(loanId, "10000.00", "12.00", 12, "USD");

        mockMvc.perform(post("/api/v1/loan/{loanId}/disburse", loanId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_LOAN_OFFICER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "transactionReference": "DISB-LN-ELMS181-EOD",
                                  "settlementAccountId": "ACC-BORROWER-102",
                                  "disbursementDate": "2026-01-01",
                                  "firstDueDate": "2026-02-01"
                                }
                                """))
                .andExpect(status().isOk());

        // UC16: Actual/365 EOD accrual on 10,000.00 @ 12% = 3.29 USD, idempotent on rerun
        mockMvc.perform(post("/api/v1/loan/{loanId}/accruals/eod", loanId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_LOAN_OFFICER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"businessDate\":\"2026-01-02\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dailyAccruedAmount").value(3.29))
                .andExpect(jsonPath("$.totalAccruedInterest").value(3.29))
                .andExpect(jsonPath("$.dayCountConvention").value("ACTUAL_365"))
                .andExpect(jsonPath("$.replayed").value(false));

        mockMvc.perform(post("/api/v1/loan/{loanId}/accruals/eod", loanId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_LOAN_OFFICER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"businessDate\":\"2026-01-02\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAccruedInterest").value(3.29))
                .andExpect(jsonPath("$.replayed").value(true));

        // UC18: Payment within 5-day grace period (due 2026-02-01, paid 2026-02-05) incurs 0 late fee
        MvcResult instResult = mockMvc.perform(get("/api/v1/loan/{loanId}/installments", loanId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode installments = objectMapper.readTree(instResult.getResponse().getContentAsString());
        BigDecimal inst1Total = installments.get(0).get("interestDue").decimalValue()
                .add(installments.get(0).get("principalDue").decimalValue());

        mockMvc.perform(post("/api/v1/loan/{loanId}/repayments", loanId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .header("Idempotency-Key", "PAY-UC18-GRACE")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"transactionReference\":\"PAY-UC18-GRACE\",\"amount\":" + inst1Total
                                + ",\"currency\":\"USD\",\"paymentDate\":\"2026-02-05\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.installmentStatus").value("PAID"))
                .andExpect(jsonPath("$.lateFeeCharged").value(0.00))
                .andExpect(jsonPath("$.delinquencyStatus").value("CURRENT"))
                .andExpect(jsonPath("$.daysPastDue").value(0));

        // UC19 + REF-LATE-ONCE: Installment #2 due 2026-03-01 unpaid past 5-day grace -> EOD on 2026-03-07
        mockMvc.perform(post("/api/v1/loan/{loanId}/delinquency/eod", loanId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_LOAN_OFFICER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"businessDate\":\"2026-03-07\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.delinquencyStatus").value("OVERDUE"))
                .andExpect(jsonPath("$.daysPastDue").value(6))
                .andExpect(jsonPath("$.lateFeeAssessedNow").value(25.00))
                .andExpect(jsonPath("$.totalLateFeesDue").value(25.00))
                .andExpect(jsonPath("$.overdueNotificationEmitted").value(true));

        // REF-LATE-ONCE: Rerun EOD for same business date must NOT double-assess late fee
        mockMvc.perform(post("/api/v1/loan/{loanId}/delinquency/eod", loanId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_LOAN_OFFICER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"businessDate\":\"2026-03-07\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lateFeeAssessedNow").value(0.00))
                .andExpect(jsonPath("$.totalLateFeesDue").value(25.00))
                .andExpect(jsonPath("$.overdueNotificationEmitted").value(false));

        // REF-CONC: 20 concurrent repayments on same active loan preserve exact balance with 0 lost updates
        String concLoanId = "LN-ELMS181-CONC";
        createApprovedLoan(concLoanId, "10000.00", "0.00", 12, "USD");
        mockMvc.perform(post("/api/v1/loan/{loanId}/disburse", concLoanId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_LOAN_OFFICER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "transactionReference": "DISB-LN-ELMS181-CONC",
                                  "settlementAccountId": "ACC-BORROWER-103",
                                  "disbursementDate": "2026-01-01",
                                  "firstDueDate": "2026-02-01"
                                }
                                """))
                .andExpect(status().isOk());

        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            List<Callable<Integer>> tasks = new ArrayList<>();
            for (int i = 0; i < 20; i++) {
                final int idx = i;
                tasks.add(() -> mockMvc.perform(post("/api/v1/loan/{loanId}/repayments", concLoanId)
                                .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                                .header("Idempotency-Key", "CONC-PAY-" + idx)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"transactionReference\":\"CONC-PAY-" + idx
                                        + "\",\"amount\":50.00,\"currency\":\"USD\",\"paymentDate\":\"2026-02-01\"}"))
                        .andReturn().getResponse().getStatus());
            }
            List<Future<Integer>> futures = pool.invokeAll(tasks);
            for (Future<Integer> future : futures) {
                assertThat(future.get(15, TimeUnit.SECONDS)).isEqualTo(200);
            }
        } finally {
            pool.shutdownNow();
        }

        // Verify 20 * 50.00 = 1000.00 reduced cleanly -> 9000.00 remaining
        MvcResult afterConc = mockMvc.perform(get("/loan/{loanId}", concLoanId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode loanJson = objectMapper.readTree(afterConc.getResponse().getContentAsString());
        assertThat(loanJson.get("loanAgreementDto").get("loanAmount").decimalValue())
                .isEqualByComparingTo("9000.00");
    }

    private void createApprovedLoan(String loanId, String amount, String rate, int installments, String currency)
            throws Exception {
        String payload = """
                {
                  "agreementUUID": "%s",
                  "loanProductType": "PERSONAL",
                  "interestRate": %s,
                  "loanServiceFees": 0.00,
                  "payeeCif": "CIF-ELMS181",
                  "loanAmount": %s,
                  "installments": %d,
                  "enumLoanAgreementStatus": "APPROVED",
                  "loanCurrency": "%s",
                  "loanVersion": 0
                }
                """.formatted(loanId, rate, amount, installments, currency);
        mockMvc.perform(post("/loan")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_LOAN_OFFICER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated());
    }
}
