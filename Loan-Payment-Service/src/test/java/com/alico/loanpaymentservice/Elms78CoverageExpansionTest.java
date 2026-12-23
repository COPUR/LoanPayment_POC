package com.alico.loanpaymentservice;

import com.alico.loanpaymentservice.controller.GlobalExceptionHandler;
import com.alico.loanpaymentservice.controller.LoanPaymentThresholdController;
import com.alico.loanpaymentservice.controller.LoanPaymentsController;
import com.alico.loanpaymentservice.dto.CreateThresholdRequestDto;
import com.alico.loanpaymentservice.dto.SubmitPaymentResponseDto;
import com.alico.loanpaymentservice.entity.LoanPaymentArrangement;
import com.alico.loanpaymentservice.outbox.OutboxPublisher;
import com.alico.loanpaymentservice.outbox.events.OutboxEvent;
import com.alico.loanpaymentservice.outbox.repo.OutboxEventRepository;
import com.alico.loanpaymentservice.security.SecurityConfig;
import com.alico.loanpaymentservice.service.LoanPaymentService;
import com.alico.loanpaymentservice.service.LoanPaymentThresholdService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class Elms78CoverageExpansionTest {

    @Test
    void thresholdControllerCoversGetCreateUpdateAndConflictErrorPaths() throws Exception {
        LoanPaymentThresholdService thresholdService = mock(LoanPaymentThresholdService.class);
        LoanPaymentThresholdController controller = new LoanPaymentThresholdController();
        ReflectionTestUtils.setField(controller, "thresholdService", thresholdService);
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(controller).build();

        when(thresholdService.getThresholdValue("MAX_ONE_TIME_PAY", "DEFAULT_PRODUCT")).thenReturn("5000");
        when(thresholdService.getThresholdValue("MISSING", "DEFAULT_PRODUCT")).thenReturn(null);

        mockMvc.perform(get("/loan-payment/thresholds/DEFAULT_PRODUCT/MAX_ONE_TIME_PAY"))
                .andExpect(status().isOk())
                .andExpect(content().string("5000"));
        mockMvc.perform(get("/loan-payment/thresholds/DEFAULT_PRODUCT/MISSING"))
                .andExpect(status().isNotFound());

        doNothing().doThrow(new DuplicateKeyException("dup"))
                .doThrow(new IllegalArgumentException("bad"))
                .when(thresholdService).createThreshold(any(CreateThresholdRequestDto.class));

        mockMvc.perform(post("/loan-payment/thresholds")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"thresholdKey\":\"K1\",\"productCode\":\"P1\",\"thresholdValue\":\"100\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/loan-payment/thresholds")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"thresholdKey\":\"K1\",\"productCode\":\"P1\",\"thresholdValue\":\"100\"}"))
                .andExpect(status().isConflict());
        mockMvc.perform(post("/loan-payment/thresholds")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"thresholdKey\":\"K1\",\"productCode\":\"P1\",\"thresholdValue\":\"100\"}"))
                .andExpect(status().isBadRequest());

        doNothing()
                .doThrow(new IllegalArgumentException("bad ver"))
                .doThrow(new OptimisticLockingFailureException("stale"))
                .doThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "missing"))
                .when(thresholdService).updateThresholdValue(anyString(), anyString(), anyString(), any());

        mockMvc.perform(put("/loan-payment/thresholds/P1/K1").param("newValue", "200").param("newVersion", "2"))
                .andExpect(status().isOk());
        mockMvc.perform(put("/loan-payment/thresholds/P1/K1").param("newValue", "200").param("newVersion", "2"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/loan-payment/thresholds/P1/K1").param("newValue", "200").param("newVersion", "2"))
                .andExpect(status().isConflict());
        mockMvc.perform(put("/loan-payment/thresholds/P1/K1").param("newValue", "200").param("newVersion", "2"))
                .andExpect(status().isNotFound());
    }

    @Test
    void legacyControllerSupportsCrudIdempotencySuspenseAndThresholdValidation() throws Exception {
        LoanPaymentService paymentService = mock(LoanPaymentService.class);
        LoanPaymentThresholdService thresholdService = mock(LoanPaymentThresholdService.class);
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new LoanPaymentsController(paymentService, thresholdService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        LoanPaymentArrangement arr = new LoanPaymentArrangement();
        arr.setArrangementUUID("arr-leg-1");
        arr.setLoanAgreementUUID("loan-leg-1");
        arr.setTotalAmount(new BigDecimal("1000.00"));
        arr.setRemainingAmount(new BigDecimal("500.00"));
        arr.setPaidAmount(new BigDecimal("500.00"));
        arr.setUnappliedSuspense(new BigDecimal("25.00"));
        arr.setInstallmentSize(5);
        arr.setArrangementVersion(1L);
        arr.setExpectedPaymentDate(LocalDateTime.of(2027, 2, 1, 0, 0));

        when(thresholdService.getThresholdValue("MAX_LOANPAYMENT_TOTAL", "DEFAULT_PRODUCT")).thenReturn("2000");
        when(thresholdService.getThresholdValue("MAX_ONE_TIME_PAY", "DEFAULT_PRODUCT")).thenReturn("1500");
        when(paymentService.createArrangement(any())).thenReturn(arr);
        when(paymentService.getArrangement("arr-leg-1")).thenReturn(arr);
        when(paymentService.updateArrangement(eq("arr-leg-1"), any())).thenReturn(arr);

        mockMvc.perform(post("/payment/loan/arrangement")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"loanAgreementUUID\":\"loan-leg-1\",\"totalAmount\":1000,\"installmentSize\":5}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.unappliedSuspenseAmount").value(25.00));

        mockMvc.perform(get("/payment/loan/arrangement/arr-leg-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.arrangementUUID").value("arr-leg-1"));

        mockMvc.perform(put("/payment/loan/arrangement/arr-leg-1")
                        .header("If-Match", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"totalAmount\":1200,\"installmentSize\":6}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unappliedSuspenseAmount").value(25.00));

        when(paymentService.submitPayment(any())).thenReturn(SubmitPaymentResponseDto.builder()
                .transactionId("tx-leg-1")
                .arrangementUUID("arr-leg-1")
                .finalPaidAmount(new BigDecimal("100.00"))
                .updatedRemainingAmount(new BigDecimal("400.00"))
                .updatedArrangementVersion(2L)
                .build());

        mockMvc.perform(post("/payment/loan/submit-payment")
                        .header("If-Match", "1")
                        .header("Idempotency-Key", "leg-key-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"arrangementUUID\":\"arr-leg-1\",\"payAmount\":100}"))
                .andExpect(status().isOk())
                .andExpect(header().string("ETag", "2"));

        // Validation and threshold failures
        mockMvc.perform(post("/payment/loan/arrangement")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"loanAgreementUUID\":\"\",\"totalAmount\":-1,\"installmentSize\":0}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/payment/loan/arrangement")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"loanAgreementUUID\":\"loan-1\",\"totalAmount\":-1,\"installmentSize\":1}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/payment/loan/arrangement")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"loanAgreementUUID\":\"loan-1\",\"totalAmount\":100,\"installmentSize\":0}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/payment/loan/arrangement")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"loanAgreementUUID\":\"loan-1\",\"totalAmount\":9999,\"installmentSize\":1}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/payment/loan/arrangement/arr-leg-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"totalAmount\":9999,\"arrangementVersion\":0}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/payment/loan/arrangement/arr-leg-1")
                        .header("If-Match", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"totalAmount\":9999}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/payment/loan/submit-payment")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"arrangementUUID\":\"\",\"payAmount\":10}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/payment/loan/submit-payment")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"arrangementUUID\":\"arr-1\",\"payAmount\":0}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/payment/loan/submit-payment")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"arrangementUUID\":\"arr-1\",\"payAmount\":9999}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @SuppressWarnings("unchecked")
    void outboxPublisherRoutesAllAggregateTypesExceptionHandlerAndSecurityRealmRolesWork() {
        OutboxEventRepository outboxRepo = mock(OutboxEventRepository.class);
        KafkaTemplate<String, String> kafkaTemplate = mock(KafkaTemplate.class);
        OutboxPublisher publisher = new OutboxPublisher(outboxRepo, kafkaTemplate, new ObjectMapper());

        OutboxEvent e1 = new OutboxEvent();
        e1.setAggregateType("PAYMENT_ARRANGEMENT");
        e1.setAggregateId("arr-1");
        e1.setPayloadJson("{}");
        OutboxEvent e2 = new OutboxEvent();
        e2.setAggregateType("LOAN_UPDATE");
        e2.setAggregateId("loan-1");
        e2.setPayloadJson("{}");
        OutboxEvent e3 = new OutboxEvent();
        e3.setAggregateType("OTHER");
        e3.setAggregateId("other-1");
        e3.setPayloadJson("{}");

        when(outboxRepo.findPendingBatchForUpdateSkipLocked(anyInt())).thenReturn(List.of(e1, e2, e3));
        when(kafkaTemplate.send(anyString(), anyString(), anyString()))
                .thenReturn(CompletableFuture.completedFuture(null));

        publisher.publishOutboxEvents();
        verify(kafkaTemplate).send("general-transactions-loanpayment", "arr-1", "{}");
        verify(kafkaTemplate).send("loan-updates", "loan-1", "{}");
        verify(kafkaTemplate).send("general-transactions-loanpayment", "other-1", "{}");
        verify(outboxRepo, times(3)).save(any(OutboxEvent.class));

        when(outboxRepo.findPendingBatchForUpdateSkipLocked(anyInt())).thenReturn(List.of(e1));
        when(kafkaTemplate.send(anyString(), anyString(), anyString())).thenThrow(new RuntimeException("broker down"));
        assertThatThrownBy(publisher::publishOutboxEvents).isInstanceOf(RuntimeException.class);

        GlobalExceptionHandler geh = new GlobalExceptionHandler();
        assertThat(geh.handleOptimisticLock(new OptimisticLockingFailureException("v")).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);
        assertThat(geh.handleBadRequest(new IllegalArgumentException("bad")).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(geh.handleDuplicateKey(new DuplicateKeyException("dup")).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);
        assertThat(geh.handleDataIntegrityViolation(new DataIntegrityViolationException("fk")).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);

        SecurityConfig sc = new SecurityConfig();
        Jwt jwt = new Jwt("tok", Instant.now(), Instant.now().plusSeconds(60),
                Map.of("alg", "HS256"),
                Map.of("sub", "u1", "roles", List.of("USER"), "realm_access", Map.of("roles", List.of("admin"))));
        var auth = sc.jwtAuthenticationConverter().convert(jwt);
        assertThat(auth.getAuthorities().stream().map(GrantedAuthority::getAuthority).toList())
                .contains("ROLE_USER", "ROLE_ADMIN");
    }
}
