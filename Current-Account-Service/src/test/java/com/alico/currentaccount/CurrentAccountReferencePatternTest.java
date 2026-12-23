package com.alico.currentaccount;

import com.alico.currentaccount.domain.*;
import com.alico.currentaccount.dto.CurrentAccountDtos.*;
import com.alico.currentaccount.exception.*;
import com.alico.currentaccount.outbox.CurrentAccountOutboxRelay;
import com.alico.currentaccount.repository.*;
import com.alico.currentaccount.service.CurrentAccountFacade;
import com.alico.currentaccount.service.CurrentAccountTransactionalService;
import com.alico.currentaccount.service.DebitAuditService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.LockTimeoutException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.http.MediaType;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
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
class CurrentAccountReferencePatternTest extends AbstractPostgresTest {

    @Autowired
    private CurrentAccountFacade facade;
    @Autowired
    private CurrentAccountRepository accountRepo;
    @Autowired
    private AccountPostingRepository postingRepo;
    @Autowired
    private RejectedDebitAuditRepository auditRepo;
    @Autowired
    private OutboxEventRepository outboxRepo;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private MockMvc mockMvc;

    @BeforeEach
    void cleanDb() {
        outboxRepo.deleteAll();
        auditRepo.deleteAll();
        postingRepo.deleteAll();
        accountRepo.deleteAll();
    }

    @Test
    void anonymousCallsToBusinessEndpointsMustBeDeniedWith401() throws Exception {
        mockMvc.perform(get("/api/v1/accounts/ACC-ANY"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accountId\":\"ACC-ANON\",\"customerId\":\"C1\",\"currency\":\"USD\",\"initialBalance\":100.00}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void referenceDebitIdempotentReplayMismatchReversalAndRequiresNewAudit() throws Exception {
        AccountResponse created = facade.createAccount(
                new CreateAccountRequest("ACC-100", "CIF-100", "USD", new BigDecimal("1000.00")));
        assertThat(created.balance()).isEqualByComparingTo("1000.00");

        // Reference debit R1: 1000.00 - 300.00 = 700.00
        AccountPostingResponse debitResp = facade.debit(
                new DebitRequest("ACC-100", "R1", new BigDecimal("300.00"), "USD"));
        assertThat(debitResp.replayed()).isFalse();
        assertThat(debitResp.balanceAfter()).isEqualByComparingTo("700.00");

        List<OutboxEvent> events = outboxRepo.findByAggregateId("ACC-100");
        assertThat(events).hasSize(1);
        JsonNode json = objectMapper.readTree(events.get(0).getPayloadJson());
        assertThat(json.get("eventId").asText()).isNotBlank();
        assertThat(json.get("schemaVersion").asText()).isEqualTo("1.0");
        assertThat(json.get("transactionReference").asText()).isEqualTo("R1");
        assertThat(events.get(0).getEventType()).isEqualTo("CurrentAccountDebited");

        // Identical replay returns stored result without double debit
        AccountPostingResponse replay = facade.debit(
                new DebitRequest("ACC-100", "R1", new BigDecimal("300.00"), "USD"));
        assertThat(replay.replayed()).isTrue();
        assertThat(facade.getAccount("ACC-100").balance()).isEqualByComparingTo("700.00");

        // Mismatched amount or currency with same reference -> 409 conflict
        assertThatThrownBy(() -> facade.debit(
                new DebitRequest("ACC-100", "R1", new BigDecimal("250.00"), "USD")))
                .isInstanceOf(IdempotencyConflictException.class);
        assertThatThrownBy(() -> facade.debit(
                new DebitRequest("ACC-100", "R1", new BigDecimal("300.00"), "EUR")))
                .isInstanceOf(IdempotencyConflictException.class);

        // Scale > 2 rejected + audited cleanly
        assertThatThrownBy(() -> facade.debit(
                new DebitRequest("ACC-100", "R-BAD-SCALE", new BigDecimal("10.123"), "USD")))
                .isInstanceOf(InvalidPostingRequestException.class);
        assertThat(auditRepo.findByTransactionReference("R-BAD-SCALE")).hasSize(1);

        // Insufficient funds rolls back balance AND persists REQUIRES_NEW audit
        assertThatThrownBy(() -> facade.debit(
                new DebitRequest("ACC-100", "R-INSUFF", new BigDecimal("900.00"), "USD")))
                .isInstanceOf(InsufficientFundsException.class);
        assertThat(facade.getAccount("ACC-100").balance()).isEqualByComparingTo("700.00");
        List<RejectedDebitAudit> insuffAudits = auditRepo.findByTransactionReference("R-INSUFF");
        assertThat(insuffAudits).hasSize(1);
        assertThat(insuffAudits.get(0).getReasonCode()).isEqualTo("INSUFFICIENT_FUNDS");

        // Inactive account rejects and audits
        CurrentAccount acct = accountRepo.findByAccountId("ACC-100").orElseThrow();
        acct.setStatus(AccountStatus.SUSPENDED);
        acct = accountRepo.save(acct);
        assertThatThrownBy(() -> facade.debit(
                new DebitRequest("ACC-100", "R-INACT", new BigDecimal("10.00"), "USD")))
                .isInstanceOf(AccountInactiveException.class);
        assertThat(auditRepo.findByTransactionReference("R-INACT")).hasSize(1);

        // Reactivate & execute R1-REV saga compensation reversal (twice -> idempotent)
        acct.setStatus(AccountStatus.ACTIVE);
        accountRepo.save(acct);
        AccountPostingResponse rev = facade.creditReversal("R1");
        assertThat(rev.transactionReference()).isEqualTo("R1-REV");
        assertThat(rev.direction()).isEqualTo(PostingDirection.CREDIT_REVERSAL);
        assertThat(rev.balanceAfter()).isEqualByComparingTo("1000.00");

        AccountPostingResponse revReplay = facade.creditReversal("R1");
        assertThat(revReplay.replayed()).isTrue();
        assertThat(facade.getAccount("ACC-100").balance()).isEqualByComparingTo("1000.00");

        assertThatThrownBy(() -> facade.creditReversal("R1-REV"))
                .isInstanceOf(InvalidPostingRequestException.class);
    }

    @Test
    void httpEndpointsErrorMappingsLexicographicTransferAndOutboxRelayModesWork() throws Exception {
        var officerJwt = jwt().authorities(new SimpleGrantedAuthority("ROLE_LOAN_OFFICER"));
        var customerJwt = jwt().authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"));

        // Customer cannot open accounts (requires LOAN_OFFICER or ADMIN) -> 403
        mockMvc.perform(post("/api/v1/accounts")
                        .with(customerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accountId\":\"ACC-FORBID\",\"customerId\":\"C1\",\"currency\":\"USD\",\"initialBalance\":100.00}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/accounts")
                        .with(officerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accountId\":\"ACC-Z\",\"customerId\":\"C1\",\"currency\":\"USD\",\"initialBalance\":500.00}"))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/v1/accounts")
                        .with(officerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accountId\":\"ACC-A\",\"customerId\":\"C2\",\"currency\":\"USD\",\"initialBalance\":500.00}"))
                .andExpect(status().isCreated());

        // Lexicographic lock order verifies ACC-A is locked before ACC-Z regardless of transfer direction
        mockMvc.perform(post("/api/v1/accounts/transfers")
                        .with(customerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fromAccountId\":\"ACC-Z\",\"toAccountId\":\"ACC-A\",\"transactionReference\":\"TRF-1\",\"amount\":150.00,\"currency\":\"USD\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lockAcquisitionOrder[0]").value("ACC-A"))
                .andExpect(jsonPath("$.lockAcquisitionOrder[1]").value("ACC-Z"))
                .andExpect(jsonPath("$.fromBalanceAfter").value(350.00))
                .andExpect(jsonPath("$.toBalanceAfter").value(650.00));

        mockMvc.perform(get("/api/v1/accounts/ACC-A").with(customerJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(650.00));

        mockMvc.perform(get("/api/v1/accounts/MISSING").with(customerJwt))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/v1/accounts/ACC-A/debits")
                        .with(customerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accountId\":\"ACC-A\",\"transactionReference\":\"HTTP-D1\",\"amount\":100.00,\"currency\":\"USD\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balanceAfter").value(550.00));

        mockMvc.perform(post("/api/v1/accounts/ACC-A/debits")
                        .with(customerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accountId\":\"ACC-A\",\"transactionReference\":\"HTTP-D1\",\"amount\":200.00,\"currency\":\"USD\"}"))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/v1/accounts/ACC-A/debits")
                        .with(customerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accountId\":\"ACC-A\",\"transactionReference\":\"HTTP-BAD\",\"amount\":9999.00,\"currency\":\"USD\"}"))
                .andExpect(status().isUnprocessableEntity());

        mockMvc.perform(post("/api/v1/accounts/ACC-A/debits")
                        .with(customerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accountId\":\"ACC-A\",\"transactionReference\":\"HTTP-EUR\",\"amount\":10.00,\"currency\":\"EUR\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/accounts/reversals")
                        .with(officerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"originalTransactionReference\":\"HTTP-D1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balanceAfter").value(650.00));

        // Relay skip-locked vs debezium mode check
        @SuppressWarnings("unchecked")
        KafkaTemplate<String, String> kafkaTemplate = mock(KafkaTemplate.class);
        when(kafkaTemplate.send(anyString(), anyString(), anyString()))
                .thenReturn(CompletableFuture.completedFuture(null));

        CurrentAccountOutboxRelay debeziumRelay = new CurrentAccountOutboxRelay(
                outboxRepo, kafkaTemplate, "debezium", 50, "current-account-events");
        assertThat(debeziumRelay.publishOutboxEvents()).isZero();
        verifyNoInteractions(kafkaTemplate);

        CurrentAccountOutboxRelay pollerRelay = new CurrentAccountOutboxRelay(
                outboxRepo, kafkaTemplate, "skip-locked", 50, "current-account-events");
        int published = pollerRelay.publishOutboxEvents();
        assertThat(published).isGreaterThanOrEqualTo(3);
        verify(kafkaTemplate, atLeast(3)).send(anyString(), anyString(), anyString());

        // Lock contention mapping via facade unit check -> 503 via GlobalExceptionHandler
        CurrentAccountTransactionalService failingTx = mock(CurrentAccountTransactionalService.class);
        DebitAuditService mockAudit = mock(DebitAuditService.class);
        when(failingTx.debitTransactional(any())).thenThrow(new CannotAcquireLockException("timeout", new LockTimeoutException("3000")));
        CurrentAccountFacade mockFacade = new CurrentAccountFacade(failingTx, mockAudit);
        assertThatThrownBy(() -> mockFacade.debit(new DebitRequest("ACC-A", "L1", BigDecimal.TEN, "USD")))
                .isInstanceOf(LockContentionException.class);
    }
}
