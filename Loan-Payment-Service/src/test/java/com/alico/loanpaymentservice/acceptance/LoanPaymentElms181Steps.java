package com.alico.loanpaymentservice.acceptance;

import com.alico.loanpaymentservice.dto.SubmitPaymentRequestDto;
import com.alico.loanpaymentservice.dto.SubmitPaymentResponseDto;
import com.alico.loanpaymentservice.entity.LoanPaymentArrangement;
import com.alico.loanpaymentservice.outbox.OutboxPublisher;
import com.alico.loanpaymentservice.outbox.events.OutboxEvent;
import com.alico.loanpaymentservice.outbox.repo.OutboxEventRepository;
import com.alico.loanpaymentservice.repository.LoanPaymentArrangementRepository;
import com.alico.loanpaymentservice.repository.LoanPaymentTxRepository;
import com.alico.loanpaymentservice.service.LoanPaymentService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

public class LoanPaymentElms181Steps {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private LoanPaymentService paymentService;

    @Autowired
    private LoanPaymentArrangementRepository arrangementRepo;

    @Autowired
    private LoanPaymentTxRepository txRepo;

    @Autowired
    private OutboxEventRepository outboxRepo;

    private String idemArrangementId;
    private String idemKey;
    private JsonNode firstIdemResponse;
    private JsonNode secondIdemResponse;

    private String concArrangementId;
    private int publishedOutboxCount;
    private Set<String> publishedOutboxPayloads;

    private String sagaArrangementId;
    private String sagaIdemKey;
    private JsonNode reversalResponse;

    @Given("a duplicate payment command arrives with the same idempotency key")
    public void duplicatePaymentCommandSetup() {
        this.idemArrangementId = "arr-bdd-elms181-idem";
        this.idemKey = "idem-1";
        LoanPaymentArrangement arrangement = new LoanPaymentArrangement();
        arrangement.setArrangementUUID(this.idemArrangementId);
        arrangement.setLoanAgreementUUID("loan-bdd-elms181-idem");
        arrangement.setTotalAmount(new BigDecimal("1000.00"));
        arrangement.setCurrency("USD");
        arrangement.setInstallmentSize(4);
        arrangement.setExpectedPaymentDate(LocalDateTime.of(2026, 6, 1, 0, 0));
        arrangementRepo.save(arrangement);
    }

    @When("the payment service processes both requests")
    public void processDuplicatePaymentRequests() throws Exception {
        String payload = """
                {
                  "arrangementUUID": "%s",
                  "payAmount": 250.00,
                  "currency": "USD",
                  "paymentDate": "2026-06-03T10:00:00"
                }
                """.formatted(this.idemArrangementId);

        MvcResult r1 = mockMvc.perform(post("/api/v1/payment/loan/submit-payment")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .header("Idempotency-Key", this.idemKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andReturn();
        assertEquals(200, r1.getResponse().getStatus());
        this.firstIdemResponse = objectMapper.readTree(r1.getResponse().getContentAsString());

        MvcResult r2 = mockMvc.perform(post("/api/v1/payment/loan/submit-payment")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .header("Idempotency-Key", this.idemKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andReturn();
        assertEquals(200, r2.getResponse().getStatus());
        this.secondIdemResponse = objectMapper.readTree(r2.getResponse().getContentAsString());
    }

    @Then("only one ledger posting is committed and the original result is returned")
    public void verifySingleLedgerPostingAndOriginalResult() {
        assertNotNull(firstIdemResponse);
        assertNotNull(secondIdemResponse);
        assertEquals(firstIdemResponse.get("transactionId").asText(), secondIdemResponse.get("transactionId").asText());
        assertEquals(0, secondIdemResponse.get("penalty").decimalValue().compareTo(BigDecimal.ZERO));
        assertEquals(1L, txRepo.count());
    }

    @And("currency invariants hold")
    public void verifyCurrencyInvariantsHold() throws Exception {
        MvcResult crossCcy = mockMvc.perform(post("/api/v1/payment/loan/submit-payment")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .header("Idempotency-Key", "eur-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "arrangementUUID": "%s",
                                  "payAmount": 100.00,
                                  "currency": "EUR",
                                  "paymentDate": "2026-06-03T10:00:00"
                                }
                                """.formatted(this.idemArrangementId)))
                .andReturn();
        assertEquals(400, crossCcy.getResponse().getStatus());
        assertEquals(1L, txRepo.count());
    }

    @Given("concurrent payment executions target the same account")
    public void setupConcurrentPaymentExecutions() {
        this.concArrangementId = "arr-bdd-elms181-conc";
        LoanPaymentArrangement arrangement = new LoanPaymentArrangement();
        arrangement.setArrangementUUID(this.concArrangementId);
        arrangement.setLoanAgreementUUID("loan-bdd-elms181-conc");
        arrangement.setTotalAmount(new BigDecimal("1000.00"));
        arrangement.setCurrency("USD");
        arrangement.setInstallmentSize(10);
        arrangement.setExpectedPaymentDate(LocalDateTime.of(2026, 7, 1, 0, 0));
        arrangementRepo.save(arrangement);
    }

    @When("the concurrency and outbox PoT suite runs")
    @SuppressWarnings("unchecked")
    public void runConcurrencyAndOutboxPotSuite() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            List<Callable<SubmitPaymentResponseDto>> tasks = new ArrayList<>();
            for (int i = 0; i < 12; i++) {
                final int idx = i;
                tasks.add(() -> {
                    SubmitPaymentRequestDto dto = new SubmitPaymentRequestDto();
                    dto.setArrangementUUID(this.concArrangementId);
                    dto.setPayAmount(new BigDecimal("25.00"));
                    dto.setCurrency("USD");
                    dto.setIdempotencyKey("bdd-conc-k-" + idx);
                    dto.setPaymentDate(LocalDateTime.of(2026, 6, 20, 12, 0));
                    return paymentService.submitPayment(dto);
                });
            }
            for (Future<SubmitPaymentResponseDto> f : pool.invokeAll(tasks)) {
                SubmitPaymentResponseDto resp = f.get(15, TimeUnit.SECONDS);
                assertEquals(0, resp.getAppliedAmount().compareTo(new BigDecimal("25.00")));
            }
        } finally {
            pool.shutdownNow();
        }

        this.publishedOutboxPayloads = ConcurrentHashMap.newKeySet();
        KafkaTemplate<String, String> kafkaMock = mock(KafkaTemplate.class);
        when(kafkaMock.send(anyString(), anyString(), anyString())).thenAnswer(inv -> {
            this.publishedOutboxPayloads.add(inv.getArgument(2));
            return CompletableFuture.completedFuture(null);
        });
        OutboxPublisher publisher = new OutboxPublisher(outboxRepo, kafkaMock, objectMapper, "skip-locked", 50);
        int beforePending = outboxRepo.findByPublishedFalse().size();
        publisher.publishOutboxEvents();
        this.publishedOutboxCount = beforePending;
    }

    @Then("no double posting or lost update occurs")
    public void verifyNoDoublePostingOrLostUpdate() {
        LoanPaymentArrangement reloaded = arrangementRepo.findByArrangementUUID(this.concArrangementId).orElseThrow();
        assertEquals(0, reloaded.getPaidAmount().compareTo(new BigDecimal("300.00")));
        assertEquals(0, reloaded.getRemainingAmount().compareTo(new BigDecimal("700.00")));
        assertEquals(12L, txRepo.count());
    }

    @And("outbox delivery is exactly-once")
    public void verifyOutboxDeliveryIsExactlyOnce() {
        assertEquals(24, this.publishedOutboxCount);
        assertEquals(24, this.publishedOutboxPayloads.size());
        assertTrue(outboxRepo.findByPublishedFalse().isEmpty());
    }

    @Given("a downstream posting step fails mid-saga")
    public void setupMidSagaFailure() throws Exception {
        this.sagaArrangementId = "arr-bdd-elms181-saga";
        this.sagaIdemKey = "saga-1";
        LoanPaymentArrangement arrangement = new LoanPaymentArrangement();
        arrangement.setArrangementUUID(this.sagaArrangementId);
        arrangement.setLoanAgreementUUID("loan-bdd-elms181-saga");
        arrangement.setTotalAmount(new BigDecimal("1000.00"));
        arrangement.setCurrency("USD");
        arrangement.setInstallmentSize(4);
        arrangement.setExpectedPaymentDate(LocalDateTime.of(2026, 8, 1, 0, 0));
        arrangementRepo.save(arrangement);

        MvcResult payRes = mockMvc.perform(post("/api/v1/payment/loan/submit-payment")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .header("Idempotency-Key", this.sagaIdemKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "arrangementUUID": "%s",
                                  "payAmount": 300.00,
                                  "currency": "USD",
                                  "paymentDate": "2026-07-25T10:00:00"
                                }
                                """.formatted(this.sagaArrangementId)))
                .andReturn();
        assertEquals(200, payRes.getResponse().getStatus());
    }

    @When("Temporal triggers compensation activities")
    public void triggerSagaCompensationReversal() throws Exception {
        MvcResult revRes = mockMvc.perform(post("/api/v1/payment/loan/reverse-payment")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_LOAN_OFFICER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "originalIdempotencyKey": "%s",
                                  "reason": "Downstream posting failed mid-saga"
                                }
                                """.formatted(this.sagaIdemKey)))
                .andReturn();
        assertEquals(200, revRes.getResponse().getStatus());
        this.reversalResponse = objectMapper.readTree(revRes.getResponse().getContentAsString());
    }

    @Then("prior reservations are cleanly reversed")
    public void verifyPriorReservationsReversed() {
        assertNotNull(this.reversalResponse);
        assertEquals(this.sagaIdemKey + "-REV", this.reversalResponse.get("reversalReference").asText());
        assertFalse(this.reversalResponse.get("replayed").asBoolean());
        LoanPaymentArrangement reloaded = arrangementRepo.findByArrangementUUID(this.sagaArrangementId).orElseThrow();
        assertEquals(0, reloaded.getRemainingAmount().compareTo(new BigDecimal("1000.00")));
        assertEquals(0, reloaded.getPaidAmount().compareTo(BigDecimal.ZERO));
    }

    @And("audit trail records the compensation")
    public void verifyAuditTrailRecordsCompensation() {
        List<OutboxEvent> events = outboxRepo.findAll();
        boolean hasReversalAudit = events.stream()
                .anyMatch(e -> "PAYMENT_REVERSED".equals(e.getEventType())
                        && e.getPayloadJson().contains(this.sagaIdemKey + "-REV"));
        assertTrue(hasReversalAudit);
    }
}
