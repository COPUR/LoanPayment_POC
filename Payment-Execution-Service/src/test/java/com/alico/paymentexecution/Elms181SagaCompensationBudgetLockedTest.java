package com.alico.paymentexecution;

import com.alico.paymentexecution.domain.OutboxEvent;
import com.alico.paymentexecution.domain.PaymentControlRecord;
import com.alico.paymentexecution.domain.PaymentControlStatus;
import com.alico.paymentexecution.dto.PaymentExecutionDtos.PaymentControlRecordResponse;
import com.alico.paymentexecution.dto.PaymentExecutionDtos.RepaymentExecutionRequest;
import com.alico.paymentexecution.outbox.PaymentExecutionOutboxRelay;
import com.alico.paymentexecution.port.ConsumerLoanPort;
import com.alico.paymentexecution.port.CurrentAccountPort;
import com.alico.paymentexecution.repository.OutboxEventRepository;
import com.alico.paymentexecution.repository.PaymentControlRecordRepository;
import com.alico.paymentexecution.saga.LoanRepaymentActivities;
import com.alico.paymentexecution.saga.LoanRepaymentWorkflow;
import com.alico.paymentexecution.saga.LoanRepaymentWorkflowImpl;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowClientOptions;
import io.temporal.client.WorkflowFailedException;
import io.temporal.client.WorkflowOptions;
import io.temporal.testing.TestEnvironmentOptions;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Locked RED-first Proof-of-Truth suite for Payment-Execution-Service (ELMS-181 / ELMS-88..89):
 * - Temporal saga mid-flight compensation reverses prior account debit cleanly
 * - Durable compensation audit trail records reversal reference and reason via API
 * - Hard SQL and external port I/O budgets hold for happy-path, compensation, and load batches
 * - Concurrent FOR UPDATE SKIP LOCKED outbox workers deliver all saga events exactly once
 */
@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@AutoConfigureMockMvc
class Elms181SagaCompensationBudgetLockedTest extends AbstractPostgresTest {

    private static final String NAMESPACE = "fam-lend.enhanced-loan-management";
    private static final String TASK_QUEUE = "LP_PAYMENT_EXECUTION_POT_TQ";

    @Autowired
    private LoanRepaymentActivities activities;

    @Autowired
    private PaymentControlRecordRepository controlRepo;

    @Autowired
    private OutboxEventRepository outboxRepo;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @MockBean
    private CurrentAccountPort currentAccountPort;

    @MockBean
    private ConsumerLoanPort consumerLoanPort;

    @BeforeEach
    void cleanDb() {
        outboxRepo.deleteAll();
        controlRepo.deleteAll();
        reset(currentAccountPort, consumerLoanPort);
    }

    @Test
    void temporalSagaCompensationPersistsAuditTrailAndRespectsIoBudgets() throws Exception {
        Statistics stats = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        TestEnvironmentOptions envOpts = TestEnvironmentOptions.newBuilder()
                .setWorkflowClientOptions(WorkflowClientOptions.newBuilder().setNamespace(NAMESPACE).build())
                .build();
        TestWorkflowEnvironment testEnv = TestWorkflowEnvironment.newInstance(envOpts);
        try {
            Worker worker = testEnv.newWorker(TASK_QUEUE);
            worker.registerWorkflowImplementationTypes(LoanRepaymentWorkflowImpl.class);
            worker.registerActivitiesImplementations(activities);
            testEnv.start();
            WorkflowClient client = testEnv.getWorkflowClient();

            // 1. Happy path saga I/O budget proof
            stats.clear();
            LoanRepaymentWorkflow happyWf = client.newWorkflowStub(
                    LoanRepaymentWorkflow.class,
                    WorkflowOptions.newBuilder().setWorkflowId("POT-HAPPY-1").setTaskQueue(TASK_QUEUE).build());
            PaymentControlRecordResponse settled = happyWf.executeRepayment(new RepaymentExecutionRequest(
                    "POT-HAPPY-1", "LOAN-POT-1", "ARR-POT-1", "ACC-POT-1", new BigDecimal("400.00"), "USD"));
            long happySqlCount = stats.getPrepareStatementCount();

            assertThat(settled.status()).isEqualTo(PaymentControlStatus.SETTLED);
            assertThat(happySqlCount)
                    .as("4-step repayment saga must stay within bounded SQL I/O budget (<= 25 statements)")
                    .isGreaterThan(0L)
                    .isLessThanOrEqualTo(25L);
            verify(currentAccountPort, times(1))
                    .debitAccount("ACC-POT-1", "POT-HAPPY-1", new BigDecimal("400.00"), "USD");
            verify(consumerLoanPort, times(1))
                    .applyRepayment("POT-HAPPY-1", "LOAN-POT-1", "ARR-POT-1", new BigDecimal("400.00"));
            verify(currentAccountPort, never()).reverseAccountDebit("POT-HAPPY-1");

            // 2. Mid-saga failure -> Temporal compensation + durable compensation audit trail + I/O budget
            doThrow(new IllegalStateException("Consumer loan ledger unavailable"))
                    .when(consumerLoanPort)
                    .applyRepayment("POT-SAGA-COMP-1", "LOAN-POT-1", "ARR-POT-1", new BigDecimal("250.00"));

            stats.clear();
            LoanRepaymentWorkflow compWf = client.newWorkflowStub(
                    LoanRepaymentWorkflow.class,
                    WorkflowOptions.newBuilder().setWorkflowId("POT-SAGA-COMP-1").setTaskQueue(TASK_QUEUE).build());
            assertThatThrownBy(() -> compWf.executeRepayment(new RepaymentExecutionRequest(
                    "POT-SAGA-COMP-1", "LOAN-POT-1", "ARR-POT-1", "ACC-POT-1", new BigDecimal("250.00"), "USD")))
                    .isInstanceOf(WorkflowFailedException.class);
            long compSqlCount = stats.getPrepareStatementCount();

            assertThat(compSqlCount)
                    .as("Compensated repayment saga must stay within bounded SQL I/O budget (<= 25 statements)")
                    .isGreaterThan(0L)
                    .isLessThanOrEqualTo(25L);
            verify(currentAccountPort, times(1)).reverseAccountDebit("POT-SAGA-COMP-1");

            PaymentControlRecord reversed = controlRepo.findByTransactionReference("POT-SAGA-COMP-1").orElseThrow();
            assertThat(reversed.getStatus()).isEqualTo(PaymentControlStatus.REVERSED);

            List<OutboxEvent> compOutbox = outboxRepo.findByTransactionReferenceOrderByIdAsc("POT-SAGA-COMP-1");
            assertThat(compOutbox).extracting(OutboxEvent::getEventType)
                    .containsExactly("PaymentInitiated", "PaymentDebited", "PaymentReversed");

            // Query durable compensation audit trail API
            mockMvc.perform(get("/api/v1/payment-executions/POT-SAGA-COMP-1/compensation-audit"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.transactionReference").value("POT-SAGA-COMP-1"))
                    .andExpect(jsonPath("$.reversalReference").value("POT-SAGA-COMP-1-REV"))
                    .andExpect(jsonPath("$.status").value("COMPENSATED"))
                    .andExpect(jsonPath("$.amount").value(250.00))
                    .andExpect(jsonPath("$.currency").value("USD"))
                    .andExpect(jsonPath("$.reason").isNotEmpty());
        } finally {
            testEnv.close();
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void boundedLoadBatchMaintainsConstantIoAndSkipLockedWorkersDeliverExactlyOnce() throws Exception {
        Statistics stats = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        TestEnvironmentOptions envOpts = TestEnvironmentOptions.newBuilder()
                .setWorkflowClientOptions(WorkflowClientOptions.newBuilder().setNamespace(NAMESPACE).build())
                .build();
        TestWorkflowEnvironment testEnv = TestWorkflowEnvironment.newInstance(envOpts);
        try {
            Worker worker = testEnv.newWorker(TASK_QUEUE);
            worker.registerWorkflowImplementationTypes(LoanRepaymentWorkflowImpl.class);
            worker.registerActivitiesImplementations(activities);
            testEnv.start();
            WorkflowClient client = testEnv.getWorkflowClient();

            stats.clear();
            int totalExecutions = 20;
            for (int i = 0; i < totalExecutions; i++) {
                String ref = "POT-LOAD-" + i;
                LoanRepaymentWorkflow wf = client.newWorkflowStub(
                        LoanRepaymentWorkflow.class,
                        WorkflowOptions.newBuilder().setWorkflowId(ref).setTaskQueue(TASK_QUEUE).build());
                PaymentControlRecordResponse resp = wf.executeRepayment(new RepaymentExecutionRequest(
                        ref, "LOAN-LOAD", "ARR-LOAD", "ACC-LOAD", new BigDecimal("50.00"), "USD"));
                assertThat(resp.status()).isEqualTo(PaymentControlStatus.SETTLED);
            }
            long batchSql = stats.getPrepareStatementCount();
            double avgSqlPerExecution = (double) batchSql / totalExecutions;
            assertThat(avgSqlPerExecution)
                    .as("Mean SQL statements per execution must stay O(1) <= 25 (no N+1 growth)")
                    .isLessThanOrEqualTo(25.0);

            // 20 executions * 4 transitions = 80 outbox rows drained concurrently by 2 SKIP LOCKED workers
            long expectedOutbox = outboxRepo.count();
            assertThat(expectedOutbox).isEqualTo(80L);

            Set<String> publishedPayloads = ConcurrentHashMap.newKeySet();
            KafkaTemplate<String, String> kafkaTemplate = mock(KafkaTemplate.class);
            when(kafkaTemplate.send(anyString(), anyString(), anyString())).thenAnswer(inv -> {
                publishedPayloads.add(inv.getArgument(2));
                return CompletableFuture.completedFuture(null);
            });

            PaymentExecutionOutboxRelay relayA = new PaymentExecutionOutboxRelay(
                    outboxRepo, kafkaTemplate, "skip-locked", 20, "payment-execution-events");
            PaymentExecutionOutboxRelay relayB = new PaymentExecutionOutboxRelay(
                    outboxRepo, kafkaTemplate, "skip-locked", 20, "payment-execution-events");

            ExecutorService pool = Executors.newFixedThreadPool(2);
            try {
                int publishedTotal = 0;
                while (publishedTotal < expectedOutbox) {
                    Future<Integer> a = pool.submit(relayA::publishOutboxEvents);
                    Future<Integer> b = pool.submit(relayB::publishOutboxEvents);
                    publishedTotal += a.get(15, TimeUnit.SECONDS) + b.get(15, TimeUnit.SECONDS);
                }
                assertThat(publishedTotal).isEqualTo((int) expectedOutbox);
            } finally {
                pool.shutdownNow();
            }

            assertThat(publishedPayloads).hasSize((int) expectedOutbox);
            assertThat(outboxRepo.findPendingBatchForUpdateSkipLocked(100)).isEmpty();
        } finally {
            testEnv.close();
        }
    }
}
