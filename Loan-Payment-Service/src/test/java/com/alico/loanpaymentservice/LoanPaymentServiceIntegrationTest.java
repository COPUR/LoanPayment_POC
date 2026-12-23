package com.alico.loanpaymentservice;

import com.alico.loanpaymentservice.dto.*;
import com.alico.loanpaymentservice.entity.LoanPaymentArrangement;
import com.alico.loanpaymentservice.entity.LoanPaymentTx;
import com.alico.loanpaymentservice.outbox.repo.OutboxEventRepository;
import com.alico.loanpaymentservice.repository.LoanPaymentArrangementRepository;
import com.alico.loanpaymentservice.repository.LoanPaymentTxRepository;
import com.alico.loanpaymentservice.service.LoanPaymentService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class LoanPaymentServiceIntegrationTest extends AbstractPostgresTest {

    @Autowired
    private LoanPaymentService loanPaymentService;

    @Autowired
    private LoanPaymentArrangementRepository arrangementRepo;

    @Autowired
    private LoanPaymentTxRepository paymentTxRepo;

    @Autowired
    private OutboxEventRepository outboxRepo;

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        arrangementRepo.deleteAll();
        paymentTxRepo.deleteAll();
        outboxRepo.deleteAll();
    }

    @Test
    @Transactional
    void testSubmitPayment() {
        // Arrange
        LoanPaymentArrangement arrangement = new LoanPaymentArrangement();
        arrangement.setArrangementUUID("test-uuid");
        arrangement.setLoanAgreementUUID("loan-uuid");
        arrangement.setTotalAmount(BigDecimal.valueOf(1000));
        arrangement.setExpectedPaymentDate(LocalDateTime.now().plusDays(30));
        arrangementRepo.save(arrangement);

        SubmitPaymentRequestDto dto = new SubmitPaymentRequestDto();
        dto.setArrangementUUID("test-uuid");
        dto.setPayAmount(BigDecimal.valueOf(100));
        dto.setPaymentDate(LocalDateTime.now().plusDays(10));

        // Act
        SubmitPaymentResponseDto response = loanPaymentService.submitPayment(dto);

        // Assert
        assertNotNull(response);
        assertEquals("test-uuid", response.getArrangementUUID());
        assertEquals(BigDecimal.valueOf(100).setScale(2), response.getFinalPaidAmount());

        Optional<LoanPaymentArrangement> updatedArrangement = arrangementRepo.findByArrangementUUID("test-uuid");
        assertTrue(updatedArrangement.isPresent());
        assertEquals(BigDecimal.valueOf(100).setScale(2), updatedArrangement.get().getPaidAmount());

        Optional<LoanPaymentTx> paymentTx = paymentTxRepo.findById(Long.parseLong(response.getTransactionId()));
        assertTrue(paymentTx.isPresent());
        assertEquals(BigDecimal.valueOf(100).setScale(2), paymentTx.get().getPayAmount());

        assertEquals(2, outboxRepo.count());
    }
}