package com.alico.loanpaymentservice;

import com.alico.loanpaymentservice.dto.SubmitPaymentRequestDto;
import com.alico.loanpaymentservice.dto.SubmitPaymentResponseDto;
import com.alico.loanpaymentservice.entity.LoanPaymentArrangement;
import com.alico.loanpaymentservice.outbox.repo.OutboxEventRepository;
import com.alico.loanpaymentservice.repository.LoanPaymentArrangementRepository;
import com.alico.loanpaymentservice.repository.LoanPaymentTxRepository;
import com.alico.loanpaymentservice.service.LoanPaymentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Locked RED-first verification suite for ELMS-181 Loan-Payment-Service P0 requirements:
 * - Gherkin feature source of truth
 * - UC18 grace period (5 days, zero late fee) and UC19 flat post-grace late fee (25.00 USD)
 * - REF-CCY currency mismatch rejection
 * - UC10 idempotent payment reversal (-REV) restoring arrangement balance
 * - ELMS-86 concurrent repayments on the same arrangement with zero lost updates
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Elms181P0UseCasesAndPotLockedTest extends AbstractPostgresTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private LoanPaymentService paymentService;

    @Autowired
    private LoanPaymentArrangementRepository arrangementRepo;

    @Autowired
    private LoanPaymentTxRepository txRepo;

    @Autowired
    private OutboxEventRepository outboxRepo;

    @BeforeEach
    void cleanDb() {
        outboxRepo.deleteAll();
        txRepo.deleteAll();
        arrangementRepo.deleteAll();
    }

    @Test
    void gherkinFeatureSourceOfTruthCoversAllElms181ScenariosAndP0UseCases() throws Exception {
        Path root = locateRepoRoot();
        Path feature = root.resolve("features/loanpayment_p0_usecases_and_proofs.feature");
        assertThat(Files.exists(feature)).isTrue();
        String content = Files.readString(feature);
        assertThat(content)
                .contains("@ELMS-181")
                .contains("Scenario: P0 use cases execute with idempotency")
                .contains("Scenario: Exactly-once posting under concurrency")
                .contains("Scenario: Saga compensation restores consistency")
                .contains("@UC-1")
                .contains("@UC-6")
                .contains("@UC-9")
                .contains("@UC-10")
                .contains("@UC-16")
                .contains("@UC-18")
                .contains("@UC-19");
    }

    @Test
    void gracePeriodCurrencyInvariantAndIdempotentReversalWorkThroughApi() throws Exception {
        LoanPaymentArrangement arrangement = new LoanPaymentArrangement();
        arrangement.setArrangementUUID("arr-elms181-rules");
        arrangement.setLoanAgreementUUID("loan-elms181-rules");
        arrangement.setTotalAmount(new BigDecimal("1000.00"));
        arrangement.setInstallmentSize(4);
        arrangement.setExpectedPaymentDate(LocalDateTime.of(2026, 2, 1, 0, 0));
        arrangementRepo.save(arrangement);

        // REF-CCY: Cross-currency payment (EUR on USD arrangement) must fail with 400
        mockMvc.perform(post("/api/v1/payment/loan/submit-payment")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .header("Idempotency-Key", "ccy-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "arrangementUUID": "arr-elms181-rules",
                                  "payAmount": 200.00,
                                  "currency": "EUR",
                                  "paymentDate": "2026-02-01T10:00:00"
                                }
                                """))
                .andExpect(status().isBadRequest());
        assertThat(txRepo.count()).isZero();

        // UC18: Payment 3 days after due date (within 5-day grace period) must charge 0.00 penalty
        mockMvc.perform(post("/api/v1/payment/loan/submit-payment")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .header("Idempotency-Key", "grace-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "arrangementUUID": "arr-elms181-rules",
                                  "payAmount": 200.00,
                                  "currency": "USD",
                                  "paymentDate": "2026-02-04T10:00:00"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.penalty").value(0.00))
                .andExpect(jsonPath("$.appliedAmount").value(200.00))
                .andExpect(jsonPath("$.updatedRemainingAmount").value(800.00));

        // UC19: Payment past 5-day grace period (6 days late) charges 25.00 flat late fee
        mockMvc.perform(post("/api/v1/payment/loan/submit-payment")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .header("Idempotency-Key", "late-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "arrangementUUID": "arr-elms181-rules",
                                  "payAmount": 100.00,
                                  "currency": "USD",
                                  "paymentDate": "2026-02-07T10:00:00"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.penalty").value(25.00));

        // UC10: Reverse the grace-period payment -> restores 200.00 balance with -REV suffix
        mockMvc.perform(post("/api/v1/payment/loan/reverse-payment")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_LOAN_OFFICER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"originalIdempotencyKey\":\"grace-1\",\"reason\":\"chargeback\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reversalReference").value("grace-1-REV"))
                .andExpect(jsonPath("$.reversedAmount").value(200.00))
                .andExpect(jsonPath("$.replayed").value(false));

        // Idempotent reversal replay does not double-restore balance
        mockMvc.perform(post("/api/v1/payment/loan/reverse-payment")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_LOAN_OFFICER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"originalIdempotencyKey\":\"grace-1\",\"reason\":\"chargeback\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reversalReference").value("grace-1-REV"))
                .andExpect(jsonPath("$.replayed").value(true));

        LoanPaymentArrangement reloaded = arrangementRepo.findByArrangementUUID("arr-elms181-rules").orElseThrow();
        assertThat(reloaded.getRemainingAmount()).isEqualByComparingTo("875.00");
    }

    @Test
    void concurrentPaymentsOnSameArrangementPreserveExactBalanceWithZeroLostUpdates() throws Exception {
        LoanPaymentArrangement arrangement = new LoanPaymentArrangement();
        arrangement.setArrangementUUID("arr-elms181-conc");
        arrangement.setLoanAgreementUUID("loan-elms181-conc");
        arrangement.setTotalAmount(new BigDecimal("1000.00"));
        arrangement.setInstallmentSize(10);
        arrangement.setExpectedPaymentDate(LocalDateTime.of(2026, 5, 1, 0, 0));
        arrangementRepo.save(arrangement);

        ExecutorService pool = Executors.newFixedThreadPool(10);
        try {
            List<Callable<SubmitPaymentResponseDto>> tasks = new ArrayList<>();
            for (int i = 0; i < 25; i++) {
                final int idx = i;
                tasks.add(() -> {
                    SubmitPaymentRequestDto req = new SubmitPaymentRequestDto();
                    req.setArrangementUUID("arr-elms181-conc");
                    req.setPayAmount(new BigDecimal("10.00"));
                    req.setCurrency("USD");
                    req.setIdempotencyKey("elms181-conc-key-" + idx);
                    req.setPaymentDate(LocalDateTime.of(2026, 4, 20, 12, 0));
                    return paymentService.submitPayment(req);
                });
            }
            List<Future<SubmitPaymentResponseDto>> results = pool.invokeAll(tasks);
            for (Future<SubmitPaymentResponseDto> future : results) {
                SubmitPaymentResponseDto resp = future.get(15, TimeUnit.SECONDS);
                assertThat(resp.getAppliedAmount()).isEqualByComparingTo("10.00");
            }
        } finally {
            pool.shutdownNow();
        }

        LoanPaymentArrangement after = arrangementRepo.findByArrangementUUID("arr-elms181-conc").orElseThrow();
        assertThat(after.getPaidAmount()).isEqualByComparingTo("250.00");
        assertThat(after.getRemainingAmount()).isEqualByComparingTo("750.00");
        assertThat(txRepo.count()).isEqualTo(25L);
    }

    private static Path locateRepoRoot() {
        for (Path candidate : List.of(Path.of("."), Path.of(".."), Path.of("../.."))) {
            Path resolved = candidate.toAbsolutePath().normalize();
            if (Files.exists(resolved.resolve("ReadMe.md"))) {
                return resolved;
            }
        }
        throw new IllegalStateException("Repository root not found");
    }
}
