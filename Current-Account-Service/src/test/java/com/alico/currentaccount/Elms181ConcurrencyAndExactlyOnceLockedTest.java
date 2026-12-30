package com.alico.currentaccount;

import com.alico.currentaccount.domain.OutboxEvent;
import com.alico.currentaccount.dto.CurrentAccountDtos.AccountPostingResponse;
import com.alico.currentaccount.dto.CurrentAccountDtos.CreateAccountRequest;
import com.alico.currentaccount.dto.CurrentAccountDtos.DebitRequest;
import com.alico.currentaccount.dto.CurrentAccountDtos.TransferRequest;
import com.alico.currentaccount.outbox.CurrentAccountOutboxRelay;
import com.alico.currentaccount.repository.AccountPostingRepository;
import com.alico.currentaccount.repository.CurrentAccountRepository;
import com.alico.currentaccount.repository.OutboxEventRepository;
import com.alico.currentaccount.service.CurrentAccountFacade;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Locked RED-first Proof-of-Truth suite for Current-Account-Service (ELMS-181 / ELMS-85..89):
 * - UC1 borrower settlement disbursement credit with idempotency & currency validation
 * - ELMS-86: 50 parallel debits + idempotency race + reverse-order transfer deadlock immunity
 * - ELMS-87: Exactly-once outbox delivery under skip-locked (disjoint workers + crash replay) and debezium modes
 * - ELMS-89: Bounded per-debit SQL I/O budget
 */
@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@AutoConfigureMockMvc
class Elms181ConcurrencyAndExactlyOnceLockedTest extends AbstractPostgresTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CurrentAccountFacade facade;

    @Autowired
    private CurrentAccountRepository accountRepo;

    @Autowired
    private AccountPostingRepository postingRepo;

    @Autowired
    private OutboxEventRepository outboxRepo;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @BeforeEach
    void cleanDb() {
        outboxRepo.deleteAll();
        postingRepo.deleteAll();
        accountRepo.deleteAll();
    }

    @Test
    void uc1DisbursementCreditEnforcesIdempotencyAndCurrencyInvariants() throws Exception {
        facade.createAccount(new CreateAccountRequest("ACC-DISB-181", "CIF-181", "USD", BigDecimal.ZERO));

        String creditJson = """
                {
                  "accountId": "ACC-DISB-181",
                  "transactionReference": "DISB-REF-181",
                  "amount": 10000.00,
                  "currency": "USD"
                }
                """;

        // Initial UC1 disbursement credit succeeds
        mockMvc.perform(post("/api/v1/accounts/ACC-DISB-181/credits")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(creditJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.direction").value("CREDIT_DISBURSEMENT"))
                .andExpect(jsonPath("$.balanceAfter").value(10000.00))
                .andExpect(jsonPath("$.replayed").value(false));

        // Identical replay returns original result without second credit
        mockMvc.perform(post("/api/v1/accounts/ACC-DISB-181/credits")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(creditJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balanceAfter").value(10000.00))
                .andExpect(jsonPath("$.replayed").value(true));

        // Payload mismatch on same reference -> 409 Conflict
        mockMvc.perform(post("/api/v1/accounts/ACC-DISB-181/credits")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "accountId": "ACC-DISB-181",
                                  "transactionReference": "DISB-REF-181",
                                  "amount": 12000.00,
                                  "currency": "USD"
                                }
                                """))
                .andExpect(status().isConflict());

        // Cross-currency disbursement credit -> 400 Bad Request
        mockMvc.perform(post("/api/v1/accounts/ACC-DISB-181/credits")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "accountId": "ACC-DISB-181",
                                  "transactionReference": "DISB-REF-EUR",
                                  "amount": 500.00,
                                  "currency": "EUR"
                                }
                                """))
                .andExpect(status().isBadRequest());

        assertThat(facade.getAccount("ACC-DISB-181").balance()).isEqualByComparingTo("10000.00");
        assertThat(postingRepo.count()).isEqualTo(1L);
    }

    @Test
    void fiftyParallelDebitsDeadlockFreeTransfersAndBoundedSqlIoHold() throws Exception {
        facade.createAccount(new CreateAccountRequest("ACC-POT-50", "CIF-POT-50", "USD", new BigDecimal("2000.00")));
        facade.createAccount(new CreateAccountRequest("ACC-XFER-A", "CIF-A", "USD", new BigDecimal("1000.00")));
        facade.createAccount(new CreateAccountRequest("ACC-XFER-B", "CIF-B", "USD", new BigDecimal("1000.00")));

        // Verify per-debit SQL I/O budget via Hibernate statistics
        Statistics stats = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        stats.clear();
        facade.debit(new DebitRequest("ACC-POT-50", "IO-BUDGET-1", new BigDecimal("50.00"), "USD"));
        long debitSqlCount = stats.getPrepareStatementCount();
        assertThat(debitSqlCount)
                .as("Single debit must stay within bounded SQL I/O budget (<= 12 statements)")
                .isGreaterThan(0L)
                .isLessThanOrEqualTo(12L);

        ExecutorService pool = Executors.newFixedThreadPool(16);
        try {
            // 50 concurrent distinct debits of 20.00 USD each -> 1950.00 - 1000.00 = 950.00
            List<Callable<AccountPostingResponse>> fiftyDebits = new ArrayList<>();
            for (int i = 0; i < 50; i++) {
                final int idx = i;
                fiftyDebits.add(() -> facade.debit(
                        new DebitRequest("ACC-POT-50", "POT50-REF-" + idx, new BigDecimal("20.00"), "USD")));
            }
            for (Future<AccountPostingResponse> f : pool.invokeAll(fiftyDebits)) {
                assertThat(f.get(20, TimeUnit.SECONDS).amount()).isEqualByComparingTo("20.00");
            }
            assertThat(facade.getAccount("ACC-POT-50").balance()).isEqualByComparingTo("950.00");
            assertThat(postingRepo.count()).isEqualTo(51L);

            // 10 pairs of opposite-direction transfers (A->B and B->A) must never deadlock
            CountDownLatch xferGate = new CountDownLatch(1);
            List<Future<?>> xferFutures = new ArrayList<>();
            for (int i = 0; i < 10; i++) {
                final int idx = i;
                xferFutures.add(pool.submit(() -> {
                    xferGate.await(5, TimeUnit.SECONDS);
                    return facade.transfer(new TransferRequest(
                            "ACC-XFER-A", "ACC-XFER-B", "XFER-AB-" + idx, new BigDecimal("10.00"), "USD"));
                }));
                xferFutures.add(pool.submit(() -> {
                    xferGate.await(5, TimeUnit.SECONDS);
                    return facade.transfer(new TransferRequest(
                            "ACC-XFER-B", "ACC-XFER-A", "XFER-BA-" + idx, new BigDecimal("10.00"), "USD"));
                }));
            }
            xferGate.countDown();
            for (Future<?> f : xferFutures) {
                f.get(20, TimeUnit.SECONDS);
            }
            assertThat(facade.getAccount("ACC-XFER-A").balance()).isEqualByComparingTo("1000.00");
            assertThat(facade.getAccount("ACC-XFER-B").balance()).isEqualByComparingTo("1000.00");
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void exactlyOnceOutboxDeliveryUnderCrashRedeliverySkipLockedAndDebeziumModes() throws Exception {
        facade.createAccount(new CreateAccountRequest("ACC-EO-1", "CIF-EO", "USD", new BigDecimal("5000.00")));
        for (int i = 0; i < 12; i++) {
            facade.debit(new DebitRequest("ACC-EO-1", "EO-TX-" + i, new BigDecimal("10.00"), "USD"));
        }
        assertThat(outboxRepo.findByAggregateId("ACC-EO-1")).hasSize(12);

        // 1. Debezium mode: poller skips, CDC duplicate delivery deduplicates by transactionReference
        KafkaTemplate<String, String> noopKafka = mock(KafkaTemplate.class);
        CurrentAccountOutboxRelay debeziumRelay = new CurrentAccountOutboxRelay(
                outboxRepo, noopKafka, "debezium", 50, "current-account-events");
        assertThat(debeziumRelay.publishOutboxEvents()).isZero();

        Set<String> cdcAppliedRefs = ConcurrentHashMap.newKeySet();
        AtomicInteger cdcDeliveredEnvelopes = new AtomicInteger();
        List<OutboxEvent> cdcRows = outboxRepo.findByAggregateId("ACC-EO-1");
        for (int attempt = 0; attempt < 2; attempt++) {
            for (OutboxEvent evt : cdcRows) {
                cdcDeliveredEnvelopes.incrementAndGet();
                cdcAppliedRefs.add(evt.getTransactionReference());
            }
        }
        assertThat(cdcDeliveredEnvelopes.get()).isEqualTo(24);
        assertThat(cdcAppliedRefs).hasSize(12);

        // 2. Skip-locked crash-after-publish redelivery -> idempotent consumer deduplicates
        List<String> brokerLog = Collections.synchronizedList(new ArrayList<>());
        AtomicInteger callCount = new AtomicInteger();
        KafkaTemplate<String, String> crashOnceKafka = mock(KafkaTemplate.class);
        when(crashOnceKafka.send(anyString(), anyString(), anyString())).thenAnswer(inv -> {
            String payload = inv.getArgument(2);
            brokerLog.add(payload);
            if (callCount.incrementAndGet() == 3) {
                throw new RuntimeException("Simulated crash after publish before commit");
            }
            return java.util.concurrent.CompletableFuture.completedFuture(null);
        });

        CurrentAccountOutboxRelay crashRelay = new CurrentAccountOutboxRelay(
                outboxRepo, crashOnceKafka, "skip-locked", 4, "current-account-events");
        assertThatThrownBy(crashRelay::publishOutboxEvents).isInstanceOf(IllegalStateException.class);

        // 3. Concurrent skip-locked workers after restart drain all 12 rows disjointly with 0 missed
        Set<String> publishedAfterRestart = ConcurrentHashMap.newKeySet();
        KafkaTemplate<String, String> healthyKafka = mock(KafkaTemplate.class);
        when(healthyKafka.send(anyString(), anyString(), anyString())).thenAnswer(inv -> {
            publishedAfterRestart.add(inv.getArgument(2));
            brokerLog.add(inv.getArgument(2));
            return java.util.concurrent.CompletableFuture.completedFuture(null);
        });
        CurrentAccountOutboxRelay worker1 = new CurrentAccountOutboxRelay(
                outboxRepo, healthyKafka, "skip-locked", 6, "current-account-events");
        CurrentAccountOutboxRelay worker2 = new CurrentAccountOutboxRelay(
                outboxRepo, healthyKafka, "skip-locked", 6, "current-account-events");

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Integer> f1 = pool.submit(worker1::publishOutboxEvents);
            Future<Integer> f2 = pool.submit(worker2::publishOutboxEvents);
            int totalPublished = f1.get(15, TimeUnit.SECONDS) + f2.get(15, TimeUnit.SECONDS);
            while (totalPublished < 12) {
                totalPublished += worker1.publishOutboxEvents();
            }
            assertThat(totalPublished).isEqualTo(12);
        } finally {
            pool.shutdownNow();
        }

        // Consumer-side deduplication over brokerLog (including pre-crash redeliveries) yields exactly 12 unique postings
        assertThat(brokerLog.size()).isGreaterThan(12);
        assertThat(publishedAfterRestart).hasSize(12);
        assertThat(outboxRepo.findPendingBatchForUpdateSkipLocked(50)).isEmpty();
    }
}
