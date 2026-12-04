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
import org.springframework.kafka.core.KafkaTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class LoanPaymentServiceTest {

    private LoanPaymentArrangementRepository arrangementRepo;
    private LoanPaymentTxRepository paymentTxRepo;
    private OutboxEventRepository outboxRepo;
    private KafkaTemplate<String, String> kafkaTemplate;
    private LoanPaymentService loanPaymentService;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        arrangementRepo = mock(LoanPaymentArrangementRepository.class);
        paymentTxRepo = mock(LoanPaymentTxRepository.class);
        outboxRepo = mock(OutboxEventRepository.class);
        kafkaTemplate = mock(KafkaTemplate.class);
        loanPaymentService = new LoanPaymentService(
                arrangementRepo,
                paymentTxRepo,
                kafkaTemplate,
                null,
                outboxRepo,
                new ObjectMapper()
        );
    }

    @Test
    void testGetArrangementAndNotFound() {
        LoanPaymentArrangement arrangement = new LoanPaymentArrangement();
        arrangement.setArrangementUUID("test-uuid");
        when(arrangementRepo.findByArrangementUUID("test-uuid")).thenReturn(Optional.of(arrangement));
        when(arrangementRepo.findByArrangementUUID("missing")).thenReturn(Optional.empty());

        LoanPaymentArrangement result = loanPaymentService.getArrangement("test-uuid");
        assertNotNull(result);
        assertEquals("test-uuid", result.getArrangementUUID());

        assertThrows(IllegalArgumentException.class, () -> loanPaymentService.getArrangement("missing"));
    }

    @Test
    void testCreateArrangementPersistsAndRejectsDuplicates() {
        LoanPaymentArrangementCreateRequestDto dto = new LoanPaymentArrangementCreateRequestDto();
        dto.setArrangementUUID("arr-1");
        dto.setLoanAgreementUUID("loan-1");
        dto.setTotalAmount(BigDecimal.valueOf(1000));
        dto.setInstallmentSize(12);
        dto.setExpectedPaymentDate(LocalDateTime.now().plusDays(30));

        when(arrangementRepo.findByArrangementUUID("arr-1")).thenReturn(Optional.empty());

        LoanPaymentArrangement created = loanPaymentService.createArrangement(dto);
        assertEquals("arr-1", created.getArrangementUUID());
        verify(arrangementRepo).save(any(LoanPaymentArrangement.class));
        verify(outboxRepo).save(any(OutboxEvent.class));

        when(arrangementRepo.findByArrangementUUID("arr-1")).thenReturn(Optional.of(created));
        assertThrows(IllegalStateException.class, () -> loanPaymentService.createArrangement(dto));
    }

    @Test
    void testUpdateArrangementChecksVersionAndWritesOutbox() {
        LoanPaymentArrangement existing = new LoanPaymentArrangement();
        existing.setArrangementUUID("arr-1");
        existing.setLoanAgreementUUID("loan-1");
        existing.setArrangementVersion(1L);
        existing.setTotalAmount(BigDecimal.valueOf(1000));

        LoanPaymentArrangementUpdateRequestDto dto = new LoanPaymentArrangementUpdateRequestDto();
        dto.setArrangementVersion(1L);
        dto.setTotalAmount(BigDecimal.valueOf(1500));
        dto.setInstallmentSize(6);
        dto.setExpectedPaymentDate(LocalDateTime.now().plusDays(60));

        when(arrangementRepo.findByArrangementUUID("arr-1")).thenReturn(Optional.of(existing));

        LoanPaymentArrangement updated = loanPaymentService.updateArrangement("arr-1", dto);
        assertEquals(BigDecimal.valueOf(1500), updated.getTotalAmount());
        verify(outboxRepo).save(any(OutboxEvent.class));

        dto.setArrangementVersion(99L);
        assertThrows(IllegalStateException.class, () -> loanPaymentService.updateArrangement("arr-1", dto));
    }

    @Test
    void testSubmitPaymentAppliesEarlyDiscountAndLatePenalty() {
        LocalDateTime expected = LocalDateTime.now().plusDays(40);
        LoanPaymentArrangement arrangement = new LoanPaymentArrangement();
        arrangement.setArrangementUUID("arr-pay");
        arrangement.setLoanAgreementUUID("loan-pay");
        arrangement.setArrangementVersion(1L);
        arrangement.setTotalAmount(BigDecimal.valueOf(1000));
        arrangement.setPaidAmount(BigDecimal.ZERO);
        arrangement.setRemainingAmount(BigDecimal.valueOf(1000));
        arrangement.setExpectedPaymentDate(expected);

        when(arrangementRepo.findByArrangementUUID("arr-pay")).thenReturn(Optional.of(arrangement));
        when(paymentTxRepo.save(any(LoanPaymentTx.class))).thenAnswer(inv -> {
            LoanPaymentTx tx = inv.getArgument(0);
            tx.setId(77L);
            return tx;
        });

        SubmitPaymentRequestDto earlyDto = new SubmitPaymentRequestDto();
        earlyDto.setArrangementUUID("arr-pay");
        earlyDto.setArrangementVersion(1L);
        earlyDto.setPayAmount(BigDecimal.valueOf(100));
        earlyDto.setPaymentDate(expected.minusDays(35));

        SubmitPaymentResponseDto earlyResp = loanPaymentService.submitPayment(earlyDto);
        assertEquals("77", earlyResp.getTransactionId());
        assertTrue(earlyResp.getDiscount().compareTo(BigDecimal.ZERO) > 0);
        assertEquals(0, earlyResp.getPenalty().compareTo(BigDecimal.ZERO));

        SubmitPaymentRequestDto lateDto = new SubmitPaymentRequestDto();
        lateDto.setArrangementUUID("arr-pay");
        lateDto.setPayAmount(BigDecimal.valueOf(100));
        lateDto.setPaymentDate(expected.plusDays(10));

        SubmitPaymentResponseDto lateResp = loanPaymentService.submitPayment(lateDto);
        assertTrue(lateResp.getPenalty().compareTo(BigDecimal.ZERO) > 0);
        verify(outboxRepo, times(4)).save(any(OutboxEvent.class));
    }
}
