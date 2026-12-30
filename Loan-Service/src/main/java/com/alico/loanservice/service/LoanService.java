package com.alico.loanservice.service;

import com.alico.loanservice.dto.*;
import com.alico.loanservice.entity.LoanAgreement;
import com.alico.loanservice.entity.LoanAgreementStatus;
import com.alico.loanservice.entity.LoanExecution;
import com.alico.loanservice.outbox.events.OutboxLoanEvent;
import com.alico.loanservice.outbox.repo.OutboxEventRepository;
import com.alico.loanservice.repository.LoanAgreementRepository;
import com.alico.loanservice.repository.LoanExecutionRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

@Service
public class LoanService {
    private final LoanExecutionRepository executionRepo;
    private final LoanAgreementRepository agreementRepo;
    private final OutboxEventRepository outboxRepo;
    private final ObjectMapper objectMapper;
    private final KafkaTemplate<String, String> kafkaTemplate;

    public LoanService(LoanAgreementRepository agreementRepo,
                       OutboxEventRepository outboxRepo,
                       ObjectMapper objectMapper,
                       KafkaTemplate<String, String> kafkaTemplate,
                       LoanExecutionRepository executionRepo) {
        this.agreementRepo = agreementRepo;
        this.outboxRepo = outboxRepo;
        this.objectMapper = objectMapper;
        this.kafkaTemplate = kafkaTemplate;
        this.executionRepo = executionRepo;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public LoanResponseDto createLoan(LoanRequestDto req) {
        if (req.getAgreementUUID() != null) {
            Optional<LoanAgreement> existing =
                    agreementRepo.findByAgreementUUID(req.getAgreementUUID());
            if (existing.isPresent()) {
                throw new RuntimeException("Loan agreement with UUID already exists");
            }
        }

        LoanAgreement agreement = new LoanAgreement();
        agreement.setAgreementUUID(req.getAgreementUUID());
        agreement.setLoanProductType(req.getLoanProductType());
        agreement.setInterestRate(req.getInterestRate());
        agreement.setLoanServiceFees(req.getLoanServiceFees());
        agreement.setLoanAmount(req.getLoanAmount());
        agreement.setInstallments(req.getInstallments());
        agreement.setLoanCurrency(req.getLoanCurrency());
        agreement.setEnumLoanAgreementStatus(
                req.getEnumLoanAgreementStatus() != null
                        ? req.getEnumLoanAgreementStatus()
                        : LoanAgreementStatus.ACTIVE);
        agreement.setLoanVersion(0L);

        LoanAgreement saved = agreementRepo.save(agreement);
        LoanExecution execution = executionRepo.findByAgreementUUID(saved.getAgreementUUID())
                .orElseGet(() -> {
                    LoanExecution created = new LoanExecution(saved.getAgreementUUID(), LoanAgreementStatus.PREPARED);
                    created.setExecutionUUID(UUID.randomUUID().toString());
                    created.setDisbursementDate(LocalDate.now());
                    return executionRepo.save(created);
                });

        OutboxLoanEvent event = new OutboxLoanEvent();
        event.setAggregateType("LOAN_AGREEMENT");
        event.setAggregateId(saved.getAgreementUUID());
        event.setEventType("CREATED");
        event.setPayload(toJson(saved));
        outboxRepo.save(event);

        return toLoanResponseDto(saved, execution, "all");
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public LoanResponseDto updateLoan(String loanId, LoanUpdateRequestDto updateRequest) {
        var existingOpt = agreementRepo.findByAgreementUUID(loanId);
        if (existingOpt.isEmpty()) {
            throw new IllegalArgumentException("Loan not found");
        }
        var agreement = existingOpt.get();

        if (!agreement.getLoanVersion().equals(updateRequest.getLoanVersion())) {
            throw new IllegalStateException("Concurrency conflict: version mismatch");
        }

        if (updateRequest.getInterestRate() != null) {
            agreement.setInterestRate(updateRequest.getInterestRate());
        }
        if (updateRequest.getLoanServiceFees() != null) {
            agreement.setLoanServiceFees(updateRequest.getLoanServiceFees());
        }
        if (updateRequest.getMonetaryAmount() != null) {
            agreement.setLoanAmount(updateRequest.getMonetaryAmount());
        }
        if (updateRequest.getInstallments() != null) {
            agreement.setInstallments(updateRequest.getInstallments());
        }
        if (updateRequest.getEnumLoanAgreementStatus() != null) {
            agreement.setEnumLoanAgreementStatus(updateRequest.getEnumLoanAgreementStatus());
        }

        LoanAgreement updated = agreementRepo.save(agreement);
        LoanExecution execution = new LoanExecution(agreement.getAgreementUUID(), LoanAgreementStatus.PREPARED);

        OutboxLoanEvent loanUpdatedEvent = new OutboxLoanEvent();
        loanUpdatedEvent.setAggregateType("LOAN_AGREEMENT");
        loanUpdatedEvent.setAggregateId(updated.getAgreementUUID());
        loanUpdatedEvent.setEventType("LOAN_UPDATED");
        loanUpdatedEvent.setPayload(toJson(java.util.Map.of(
                "eventType", "LOAN_UPDATED",
                "agreementUUID", String.valueOf(updated.getAgreementUUID()))));
        outboxRepo.save(loanUpdatedEvent);

        OutboxLoanEvent execEvent = new OutboxLoanEvent();
        execEvent.setAggregateType("LOAN_EXECUTION");
        execEvent.setAggregateId(updated.getAgreementUUID());
        execEvent.setEventType("EXECUTION_PREPARED");
        execEvent.setPayload(toJson(java.util.Map.of(
                "eventType", "EXECUTION_PREPARED",
                "executionUUID", String.valueOf(execution.getExecutionUUID()),
                "agreementUUID", String.valueOf(updated.getAgreementUUID()))));
        outboxRepo.save(execEvent);
        return toLoanResponseDto(updated, execution, "all");
    }

    @Transactional(readOnly = true)
    public LoanResponseDto fetchLoanDetails(String loanId, String objectType) {
        var agreementOpt = agreementRepo.findByAgreementUUID(loanId);
        if (agreementOpt.isEmpty()) {
            throw new IllegalArgumentException("Loan not found");
        }

        var executionOpt = executionRepo.findByAgreementUUID(loanId)
                .or(() -> executionRepo.findByExecutionUUID(loanId));
        if (executionOpt.isEmpty()) {
            throw new IllegalArgumentException("Execution not found");
        }

        var agreement = agreementOpt.get();
        var execution = executionOpt.get();
        return toLoanResponseDto(agreement, execution, objectType);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void deleteLoan(String loanId) {
        var agreementOpt = agreementRepo.findByAgreementUUID(loanId);
        if (agreementOpt.isEmpty()) {
            throw new IllegalArgumentException("Loan not found");
        }
        var agreement = agreementOpt.get();
        agreementRepo.delete(agreement);

        OutboxLoanEvent event = new OutboxLoanEvent();
        event.setAggregateType("LOAN_AGREEMENT");
        event.setAggregateId(agreement.getAgreementUUID());
        event.setEventType(agreement.getEnumLoanAgreementStatus().name());
        event.setPayload(toJson(agreement));
        outboxRepo.save(event);
    }

    private String toJson(Object entity) {
        try {
            return objectMapper.writeValueAsString(entity);
        } catch (Exception e) {
            throw new RuntimeException("JSON conversion error", e);
        }
    }

    private LoanResponseDto toLoanResponseDto(LoanAgreement loanAgreementEntity, LoanExecution execEntity, String objectType) {
        LoanResponseDto.LoanResponseDtoBuilder builder = LoanResponseDto.builder()
                .loanVersion(loanAgreementEntity.getLoanVersion());

        if ("agreement".equalsIgnoreCase(objectType) || "all".equalsIgnoreCase(objectType)) {
            builder.loanAgreementDto(LoanAgreementDto.builder()
                    .agreementUUID(loanAgreementEntity.getAgreementUUID())
                    .loanProductType(loanAgreementEntity.getLoanProductType())
                    .interestRate(loanAgreementEntity.getInterestRate())
                    .loanServiceFees(loanAgreementEntity.getLoanServiceFees())
                    .loanAmount(loanAgreementEntity.getLoanAmount())
                    .installments(loanAgreementEntity.getInstallments())
                    .createdAt(loanAgreementEntity.getCreatedAt())
                    .build());
        }

        if ("execution".equalsIgnoreCase(objectType) || "all".equalsIgnoreCase(objectType)) {
            builder.loanExecutionDto(LoanExecutionDto.builder()
                    .executionUUID(execEntity.getExecutionUUID())
                    .enumLoanExecutionStatus(execEntity.getEnumLoanExecutionStatus())
                    .loanExecutionVersion(execEntity.getLoanExecutionVersion())
                    .disbursementDate(execEntity.getDisbursementDate() != null
                            ? execEntity.getDisbursementDate().toString()
                            : null)
                    .build());
        }

        return builder.build();
    }
}
