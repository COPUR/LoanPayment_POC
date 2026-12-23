package com.alico.paymentexecution;

import com.alico.paymentexecution.domain.OutboxEvent;
import com.alico.paymentexecution.domain.PaymentControlRecord;
import com.alico.paymentexecution.domain.PaymentControlStatus;
import com.alico.paymentexecution.dto.PaymentExecutionDtos.PaymentControlRecordResponse;
import com.alico.paymentexecution.dto.PaymentExecutionDtos.RepaymentExecutionRequest;
import com.alico.paymentexecution.outbox.PaymentExecutionOutboxRelay;
import com.alico.paymentexecution.port.ConsumerLoanPort;
import com.alico.paymentexecution.port.CurrentAccountPort;
import com.alico.paymentexecution.port.RestDomainPorts;
import com.alico.paymentexecution.repository.OutboxEventRepository;
import com.alico.paymentexecution.repository.PaymentControlRecordRepository;
import com.alico.paymentexecution.saga.LoanRepaymentActivities;
import com.alico.paymentexecution.saga.LoanRepaymentWorkflow;
import com.alico.paymentexecution.saga.LoanRepaymentWorkflowImpl;
import com.sun.net.httpserver.HttpServer;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowClientOptions;
import io.temporal.client.WorkflowFailedException;
import io.temporal.client.WorkflowOptions;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.testing.TestEnvironmentOptions;
import io.temporal.worker.Worker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;

import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class LoanRepaymentTemporalSagaTest extends AbstractPostgresTest {

    private static final String NAMESPACE = "fam-lend.enhanced-loan-management";
    private static final String TASK_QUEUE = "LP_PAYMENT_EXECUTION_TQ";

    @Autowired
    private LoanRepaymentActivities activities;
    @Autowired
    private PaymentControlRecordRepository controlRepo;
    @Autowired
    private OutboxEventRepository outboxRepo;
    @Autowired
    private MockMvc mockMvc;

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
    void anonymousCallsToPaymentExecutionEndpointsMustBeDeniedWith401() throws Exception {
        mockMvc.perform(get("/api/v1/payment-executions/REF-ANY"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/payment-executions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"transactionReference\":\"ANON-1\",\"loanAgreementUuid\":\"L1\",\"arrangementUuid\":\"A1\",\"accountId\":\"AC1\",\"amount\":10.00,\"currency\":\"USD\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void temporalSagaCommitsEachControlRecordStateSeparatelyAndCompensatesFailures() {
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

            // 1. Happy path: INITIATED -> DEBITED -> BOOKED -> SETTLED
            LoanRepaymentWorkflow wf1 = client.newWorkflowStub(
                    LoanRepaymentWorkflow.class,
                    WorkflowOptions.newBuilder()
                            .setWorkflowId("SAGA-OK-1")
                            .setTaskQueue(TASK_QUEUE)
                            .build());
            PaymentControlRecordResponse settled = wf1.executeRepayment(new RepaymentExecutionRequest(
                    "SAGA-OK-1", "LOAN-1", "ARR-1", "ACC-1", new BigDecimal("300.00"), "USD"));

            assertThat(settled.status()).isEqualTo(PaymentControlStatus.SETTLED);
            assertThat(settled.version()).isEqualTo(3L); // 4 separate commits: v0 INITIATED -> v1 DEBITED -> v2 BOOKED -> v3 SETTLED
            verify(currentAccountPort).debitAccount("ACC-1", "SAGA-OK-1", new BigDecimal("300.00"), "USD");
            verify(consumerLoanPort).applyRepayment("SAGA-OK-1", "LOAN-1", "ARR-1", new BigDecimal("300.00"));
            verify(currentAccountPort, never()).reverseAccountDebit("SAGA-OK-1");

            List<OutboxEvent> okOutbox = outboxRepo.findByTransactionReferenceOrderByIdAsc("SAGA-OK-1");
            assertThat(okOutbox).extracting(OutboxEvent::getEventType)
                    .containsExactly("PaymentInitiated", "PaymentDebited", "PaymentBooked", "PaymentSettled");

            // 2. Loan booking fails -> Temporal saga triggers Current Account reversal & REVERSED
            doThrow(new IllegalStateException("Loan closed")).when(consumerLoanPort)
                    .applyRepayment("SAGA-COMP-1", "LOAN-1", "ARR-1", new BigDecimal("150.00"));
            LoanRepaymentWorkflow wf2 = client.newWorkflowStub(
                    LoanRepaymentWorkflow.class,
                    WorkflowOptions.newBuilder()
                            .setWorkflowId("SAGA-COMP-1")
                            .setTaskQueue(TASK_QUEUE)
                            .build());
            assertThatThrownBy(() -> wf2.executeRepayment(new RepaymentExecutionRequest(
                    "SAGA-COMP-1", "LOAN-1", "ARR-1", "ACC-1", new BigDecimal("150.00"), "USD")))
                    .isInstanceOf(WorkflowFailedException.class);

            verify(currentAccountPort).reverseAccountDebit("SAGA-COMP-1");
            PaymentControlRecord reversed = controlRepo.findByTransactionReference("SAGA-COMP-1").orElseThrow();
            assertThat(reversed.getStatus()).isEqualTo(PaymentControlStatus.REVERSED);

            // 3. Account debit rejected -> REJECTED without triggering reversal compensation
            doThrow(new IllegalStateException("Insufficient funds")).when(currentAccountPort)
                    .debitAccount("ACC-1", "SAGA-REJ-1", new BigDecimal("9999.00"), "USD");
            LoanRepaymentWorkflow wf3 = client.newWorkflowStub(
                    LoanRepaymentWorkflow.class,
                    WorkflowOptions.newBuilder()
                            .setWorkflowId("SAGA-REJ-1")
                            .setTaskQueue(TASK_QUEUE)
                            .build());
            assertThatThrownBy(() -> wf3.executeRepayment(new RepaymentExecutionRequest(
                    "SAGA-REJ-1", "LOAN-1", "ARR-1", "ACC-1", new BigDecimal("9999.00"), "USD")))
                    .isInstanceOf(WorkflowFailedException.class);

            verify(currentAccountPort, never()).reverseAccountDebit("SAGA-REJ-1");
            PaymentControlRecord rejected = controlRepo.findByTransactionReference("SAGA-REJ-1").orElseThrow();
            assertThat(rejected.getStatus()).isEqualTo(PaymentControlStatus.REJECTED);
        } finally {
            testEnv.close();
        }
    }

    @Test
    void httpControllerRestDomainPortsAndOutboxRelayWork() throws Exception {
        var customerJwt = jwt().authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"));
        var invalidRoleJwt = jwt().authorities(new SimpleGrantedAuthority("ROLE_GUEST"));

        mockMvc.perform(post("/api/v1/payment-executions")
                        .with(invalidRoleJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"transactionReference\":\"HTTP-PE-FORBID\",\"loanAgreementUuid\":\"L1\",\"arrangementUuid\":\"A1\",\"accountId\":\"AC1\",\"amount\":200.00,\"currency\":\"USD\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/payment-executions")
                        .with(customerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"transactionReference\":\"HTTP-PE-1\",\"loanAgreementUuid\":\"L1\",\"arrangementUuid\":\"A1\",\"accountId\":\"AC1\",\"amount\":200.00,\"currency\":\"USD\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SETTLED"));

        mockMvc.perform(get("/api/v1/payment-executions/HTTP-PE-1").with(customerJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SETTLED"));

        mockMvc.perform(get("/api/v1/payment-executions/UNKNOWN").with(customerJwt))
                .andExpect(status().isNotFound());

        // Mismatched idempotency payload on same transactionReference -> 409 Conflict
        mockMvc.perform(post("/api/v1/payment-executions")
                        .with(customerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"transactionReference\":\"HTTP-PE-1\",\"loanAgreementUuid\":\"L1\",\"arrangementUuid\":\"A1\",\"accountId\":\"AC1\",\"amount\":250.00,\"currency\":\"USD\"}"))
                .andExpect(status().isConflict());

        // Verify RestDomainPorts against embedded HttpServer
        HttpServer stub = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        stub.createContext("/", ex -> {
            byte[] ok = "{}".getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(200, ok.length);
            try (OutputStream os = ex.getResponseBody()) {
                os.write(ok);
            }
        });
        stub.start();
        try {
            String baseUrl = "http://127.0.0.1:" + stub.getAddress().getPort();
            RestDomainPorts ports = new RestDomainPorts(baseUrl, baseUrl);
            ports.debitAccount("AC1", "P1", new BigDecimal("50.00"), "USD");
            ports.reverseAccountDebit("P1");
            ports.applyRepayment("P1", "L1", "A1", new BigDecimal("50.00"));
        } finally {
            stub.stop(0);
        }

        // Verify outbox relay switchable modes (debezium vs skip-locked)
        @SuppressWarnings("unchecked")
        KafkaTemplate<String, String> kafkaTemplate = mock(KafkaTemplate.class);
        when(kafkaTemplate.send(anyString(), anyString(), anyString()))
                .thenReturn(CompletableFuture.completedFuture(null));

        PaymentExecutionOutboxRelay debeziumRelay = new PaymentExecutionOutboxRelay(
                outboxRepo, kafkaTemplate, "debezium", 50, "payment-execution-events");
        assertThat(debeziumRelay.publishOutboxEvents()).isZero();

        PaymentExecutionOutboxRelay pollerRelay = new PaymentExecutionOutboxRelay(
                outboxRepo, kafkaTemplate, "skip-locked", 50, "payment-execution-events");
        assertThat(pollerRelay.publishOutboxEvents()).isGreaterThanOrEqualTo(4);
    }
}
