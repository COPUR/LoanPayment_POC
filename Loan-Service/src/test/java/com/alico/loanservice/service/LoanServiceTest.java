package com.alico.loanservice.service;

import com.alico.loanservice.dto.LoanRequestDto;
import com.alico.loanservice.dto.LoanResponseDto;
import com.alico.loanservice.dto.LoanUpdateRequestDto;
import com.alico.loanservice.entity.LoanAgreement;
import com.alico.loanservice.entity.LoanAgreementStatus;
import com.alico.loanservice.entity.LoanCurrency;
import com.alico.loanservice.entity.LoanExecution;
import com.alico.loanservice.outbox.events.OutboxLoanEvent;
import com.alico.loanservice.outbox.repo.OutboxEventRepository;
import com.alico.loanservice.repository.LoanAgreementRepository;
import com.alico.loanservice.repository.LoanExecutionRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class LoanServiceTest {

    private LoanAgreementRepository agreementRepo;
    private LoanExecutionRepository executionRepo;
    private OutboxEventRepository outboxRepo;
    private KafkaTemplate<String, String> kafkaTemplate;
    private LoanService loanService;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        agreementRepo = mock(LoanAgreementRepository.class);
        executionRepo = mock(LoanExecutionRepository.class);
        outboxRepo = mock(OutboxEventRepository.class);
        kafkaTemplate = mock(KafkaTemplate.class);
        ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();
        loanService = new LoanService(agreementRepo, outboxRepo, mapper, kafkaTemplate, executionRepo);
    }

    @Test
    void createLoanPersistsAgreementExecutionAndOutboxAndRejectsDuplicates() {
        LoanRequestDto req = new LoanRequestDto();
        req.setAgreementUUID("agr-1");
        req.setLoanProductType("PERSONAL");
        req.setInterestRate(BigDecimal.valueOf(5.5));
        req.setLoanServiceFees(BigDecimal.valueOf(100));
        req.setLoanAmount(BigDecimal.valueOf(10000));
        req.setInstallments(12);
        req.setLoanCurrency(LoanCurrency.USD);

        when(agreementRepo.findByAgreementUUID("agr-1")).thenReturn(Optional.empty());
        when(agreementRepo.save(any(LoanAgreement.class))).thenAnswer(inv -> inv.getArgument(0));
        when(executionRepo.findByAgreementUUID("agr-1")).thenReturn(Optional.empty());
        when(executionRepo.save(any(LoanExecution.class))).thenAnswer(inv -> inv.getArgument(0));

        LoanResponseDto resp = loanService.createLoan(req);
        assertEquals(0L, resp.getLoanVersion());
        assertNotNull(resp.getLoanAgreementDto());
        assertEquals("agr-1", resp.getLoanAgreementDto().getAgreementUUID());
        assertNotNull(resp.getLoanExecutionDto());
        verify(outboxRepo).save(any(OutboxLoanEvent.class));

        when(agreementRepo.findByAgreementUUID("agr-1")).thenReturn(Optional.of(new LoanAgreement()));
        assertThrows(RuntimeException.class, () -> loanService.createLoan(req));
    }

    @Test
    void updateLoanValidatesMissingVersionConflictAndPublishesKafka() {
        when(agreementRepo.findByAgreementUUID("missing")).thenReturn(Optional.empty());
        LoanUpdateRequestDto update = new LoanUpdateRequestDto();
        update.setLoanVersion(0L);
        assertThrows(IllegalArgumentException.class, () -> loanService.updateLoan("missing", update));

        LoanAgreement existing = new LoanAgreement();
        existing.setAgreementUUID("agr-2");
        existing.setLoanVersion(2L);
        existing.setEnumLoanAgreementStatus(LoanAgreementStatus.ACTIVE);
        when(agreementRepo.findByAgreementUUID("agr-2")).thenReturn(Optional.of(existing));
        when(agreementRepo.save(any(LoanAgreement.class))).thenAnswer(inv -> inv.getArgument(0));

        update.setLoanVersion(1L);
        assertThrows(IllegalStateException.class, () -> loanService.updateLoan("agr-2", update));

        update.setLoanVersion(2L);
        update.setInterestRate(BigDecimal.valueOf(4.2));
        update.setLoanServiceFees(BigDecimal.valueOf(50));
        update.setMonetaryAmount(BigDecimal.valueOf(12000));
        update.setInstallments(6);
        update.setEnumLoanAgreementStatus(LoanAgreementStatus.SUSPENDED);

        LoanResponseDto updated = loanService.updateLoan("agr-2", update);
        assertEquals(BigDecimal.valueOf(12000), updated.getLoanAgreementDto().getLoanAmount());
        verify(outboxRepo, times(2)).save(any(OutboxLoanEvent.class));
        verifyNoInteractions(kafkaTemplate);
    }

    @Test
    void fetchLoanDetailsDeleteLoanAndResponseDtoConstructor() {
        LoanAgreement agreement = new LoanAgreement();
        agreement.setAgreementUUID("agr-3");
        agreement.setLoanProductType("AUTO");
        agreement.setInterestRate(BigDecimal.valueOf(3.5));
        agreement.setLoanServiceFees(BigDecimal.TEN);
        agreement.setLoanAmount(BigDecimal.valueOf(25000));
        agreement.setInstallments(9);
        agreement.setLoanCurrency(LoanCurrency.EUR);
        agreement.setLoanVersion(1L);
        agreement.setEnumLoanAgreementStatus(LoanAgreementStatus.ACTIVE);
        agreement.setCreationTimestamp(LocalDateTime.now());

        LoanExecution execution = new LoanExecution("agr-3", LoanAgreementStatus.PREPARED);
        execution.setExecutionUUID("exec-3");
        execution.setLoanExecutionVersion(1L);
        execution.setDisbursementDate(LocalDate.of(2027, 2, 1));

        when(agreementRepo.findByAgreementUUID("agr-3")).thenReturn(Optional.of(agreement));
        when(executionRepo.findByAgreementUUID("agr-3")).thenReturn(Optional.of(execution));

        LoanResponseDto allResp = loanService.fetchLoanDetails("agr-3", "all");
        assertNotNull(allResp.getLoanAgreementDto());
        assertNotNull(allResp.getLoanExecutionDto());

        LoanResponseDto execOnly = loanService.fetchLoanDetails("agr-3", "execution");
        assertNull(execOnly.getLoanAgreementDto());
        assertNotNull(execOnly.getLoanExecutionDto());

        LoanResponseDto directDto = new LoanResponseDto(agreement, execution);
        assertEquals("agr-3", directDto.getAgreementUUID());
        assertEquals("exec-3", directDto.getLoanExecutionDto().getExecutionUUID());

        when(executionRepo.findByAgreementUUID("agr-3")).thenReturn(Optional.empty());
        when(executionRepo.findByExecutionUUID("agr-3")).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class, () -> loanService.fetchLoanDetails("agr-3", "all"));

        when(agreementRepo.findByAgreementUUID("missing")).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class, () -> loanService.fetchLoanDetails("missing", "all"));
        assertThrows(IllegalArgumentException.class, () -> loanService.deleteLoan("missing"));

        loanService.deleteLoan("agr-3");
        verify(agreementRepo).delete(agreement);
        verify(outboxRepo).save(any(OutboxLoanEvent.class));
    }
}
