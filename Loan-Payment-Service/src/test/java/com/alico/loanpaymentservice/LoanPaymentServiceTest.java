package com.alico.loanpaymentservice;

import com.alico.loanpaymentservice.dto.*;
import com.alico.loanpaymentservice.entity.LoanPaymentArrangement;
import com.alico.loanpaymentservice.entity.LoanPaymentTx;
import com.alico.loanpaymentservice.outbox.events.OutboxEvent;
import com.alico.loanpaymentservice.outbox.repo.OutboxEventRepository;
import com.alico.loanpaymentservice.repository.LoanPaymentArrangementRepository;
import com.alico.loanpaymentservice.repository.LoanPaymentTxRepository;
import com.alico.loanpaymentservice.service.LoanPaymentService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.kafka.core.KafkaTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class LoanPaymentServiceTest {

    @Mock
    private LoanPaymentArrangementRepository arrangementRepo;

    @Mock
    private LoanPaymentTxRepository paymentTxRepo;

    @Mock
    private OutboxEventRepository outboxRepo;

    @Mock
    private KafkaTemplate<String, String> kafkaTemplate;

    @Mock
    private ObjectMapper objectMapper;

    @InjectMocks
    private LoanPaymentService loanPaymentService;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
    }

    @Test
    void testGetArrangement() {
        LoanPaymentArrangement arrangement = new LoanPaymentArrangement();
        arrangement.setArrangementUUID("test-uuid");
        when(arrangementRepo.findByArrangementUUID("test-uuid")).thenReturn(Optional.of(arrangement));

        LoanPaymentArrangement result = loanPaymentService.getArrangement("test-uuid");

        assertNotNull(result);
        assertEquals("test-uuid", result.getArrangementUUID());
    }



}