package com.alico.loanpaymentservice.service;

import com.alico.loanpayments.dto.*;
import com.alico.loanpayments.entity.LoanPaymentArrangement;
import com.alico.loanpayments.entity.LoanPaymentTx;
import com.alico.loanpayments.outbox.events.OutboxEvent;
import com.alico.loanpayments.outbox.repo.OutboxEventRepository;
import com.alico.loanpayments.repository.LoanPaymentArrangementRepository;
import com.alico.loanpayments.repository.LoanPaymentTxRepository;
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

    @Test
    void testCheckConcurrency() {
        LoanPaymentArrangement arrangement = new LoanPaymentArrangement();
        arrangement.setArrangementVersion(1);

        assertDoesNotThrow(() -> loanPaymentService.checkConcurrency(arrangement, 1));
        assertThrows(IllegalStateException.class, () -> loanPaymentService.checkConcurrency(arrangement, 2));
    }

    @Test
    void testGetPaymentDate() {
        SubmitPaymentRequestDto dto = new SubmitPaymentRequestDto();
        dto.setPaymentDate(LocalDateTime.of(2023, 10, 1, 0, 0));

        LocalDateTime result = loanPaymentService.getPaymentDate(dto);

        assertEquals(LocalDateTime.of(2023, 10, 1, 0, 0), result);

        dto.setPaymentDate(null);
        result = loanPaymentService.getPaymentDate(dto);

        assertNotNull(result);
    }

    @Test
    void testCalculateDiscount() {
        LoanPaymentArrangement arrangement = new LoanPaymentArrangement();
        arrangement.setExpectedPaymentDate(LocalDateTime.of(2023, 10, 1, 0, 0));

        BigDecimal result = loanPaymentService.calculateDiscount(arrangement, LocalDateTime.of(2023, 9, 1, 0, 0), BigDecimal.valueOf(1000));

        assertEquals(BigDecimal.valueOf(1.00).setScale(2), result);

        result = loanPaymentService.calculateDiscount(arrangement, LocalDateTime.of(2023, 10, 2, 0, 0), BigDecimal.valueOf(1000));

        assertEquals(BigDecimal.ZERO.setScale(2), result);
    }

    @Test
    void testCalculatePenalty() {
        LoanPaymentArrangement arrangement = new LoanPaymentArrangement();
        arrangement.setExpectedPaymentDate(LocalDateTime.of(2023, 10, 1, 0, 0));

        BigDecimal result = loanPaymentService.calculatePenalty(arrangement, LocalDateTime.of(2023, 11, 1, 0, 0), BigDecimal.valueOf(1000));

        assertEquals(BigDecimal.valueOf(30.00).setScale(2), result);

        result = loanPaymentService.calculatePenalty(arrangement, LocalDateTime.of(2023, 9, 1, 0, 0), BigDecimal.valueOf(1000));

        assertEquals(BigDecimal.ZERO.setScale(2), result);
    }

    @Test
    void testCalculateFinalPaid() {
        BigDecimal result = loanPaymentService.calculateFinalPaid(BigDecimal.valueOf(1000), BigDecimal.valueOf(10), BigDecimal.valueOf(20));

        assertEquals(BigDecimal.valueOf(1010.00).setScale(2), result);
    }

    @Test
    void testUpdateArrangement() {
        LoanPaymentArrangement arrangement = new LoanPaymentArrangement();
        arrangement.setPaidAmount(BigDecimal.valueOf(100));
        arrangement.setTotalAmount(BigDecimal.valueOf(1000));

        loanPaymentService.updateArrangement(arrangement, BigDecimal.valueOf(200));

        assertEquals(BigDecimal.valueOf(300).setScale(2), arrangement.getPaidAmount());
        assertEquals(BigDecimal.valueOf(700).setScale(2), arrangement.getRemainingAmount());
        verify(arrangementRepo, times(1)).save(arrangement);
    }

    @Test
    void testCreatePaymentTx() {
        LoanPaymentArrangement arrangement = new LoanPaymentArrangement();
        SubmitPaymentRequestDto dto = new SubmitPaymentRequestDto();
        dto.setPayAmount(BigDecimal.valueOf(1000));

        LoanPaymentTx tx = new LoanPaymentTx();
        when(paymentTxRepo.save(any(LoanPaymentTx.class))).thenReturn(tx);

        LoanPaymentTx result = loanPaymentService.createPaymentTx(arrangement, dto, BigDecimal.valueOf(10), BigDecimal.valueOf(20), BigDecimal.valueOf(1010), LocalDateTime.now());

        assertNotNull(result);
        verify(paymentTxRepo, times(1)).save(any(LoanPaymentTx.class));
    }

    @Test
    void testInsertOutboxEvents() {
        LoanPaymentArrangement arrangement = new LoanPaymentArrangement();
        arrangement.setArrangementUUID("arrangement-uuid");
        arrangement.setLoanAgreementUUID("loan-uuid");

        LoanPaymentTx tx = new LoanPaymentTx();
        tx.setId(1L);

        loanPaymentService.insertOutboxEvents(arrangement, tx);

        verify(outboxRepo, times(2)).save(any(OutboxEvent.class));
    }

    @Test
    void testBuildSubmitPaymentResponseDto() {
        LoanPaymentArrangement arrangement = new LoanPaymentArrangement();
        arrangement.setArrangementUUID("arrangement-uuid");
        arrangement.setRemainingAmount(BigDecimal.valueOf(500));
        arrangement.setArrangementVersion(1);

        LoanPaymentTx tx = new LoanPaymentTx();
        tx.setId(1L);

        SubmitPaymentResponseDto result = loanPaymentService.buildSubmitPaymentResponseDto(tx, arrangement, BigDecimal.valueOf(1000), BigDecimal.valueOf(10), BigDecimal.valueOf(20), LocalDateTime.now());

        assertNotNull(result);
        assertEquals("1", result.getTransactionId());
        assertEquals("arrangement-uuid", result.getArrangementUUID());
        assertEquals(BigDecimal.valueOf(1000).setScale(2), result.getFinalPaidAmount());
        assertEquals(BigDecimal.valueOf(10).setScale(2), result.getDiscount());
        assertEquals(BigDecimal.valueOf(20).setScale(2), result.getPenalty());
        assertEquals(BigDecimal.valueOf(500).setScale(2), result.getUpdatedRemainingAmount());
        assertEquals(1, result.getUpdatedArrangementVersion());
    }
}