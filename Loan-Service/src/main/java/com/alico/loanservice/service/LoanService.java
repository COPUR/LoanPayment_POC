package com.alico.loanservice.service;

import com.alico.loanservice.dto.*;
import com.alico.loanservice.entity.LoanAgreement;
import com.alico.loanservice.entity.LoanAgreementStatus;
import com.alico.loanservice.entity.LoanExecution;
import com.alico.loanservice.outbox.events.OutboxLoanEvent;
import com.alico.loanservice.outbox.repo.OutboxEventRepository;
import com.alico.loanservice.repository.LoanAgreementRepository;
import com.alico.loanservice.repository.LoanExecutionRepository;
import jakarta.transaction.Transactional;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.Optional;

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
                       LoanExecutionRepository executionRepo){
        this.agreementRepo = agreementRepo;
        this.outboxRepo = outboxRepo;
        this.objectMapper = objectMapper;
        this.kafkaTemplate = kafkaTemplate;
        this.executionRepo = executionRepo;
    }

    @Transactional
    public LoanResponseDto createLoan(LoanRequestDto req) {
        // 1) Check if agreementUUID already exists
        if (req.getAgreementUUID() != null) {
            Optional<LoanAgreement> existing =
                    agreementRepo.findByAgreementUUID(req.getAgreementUUID());
            if (existing.isPresent()) {
                throw new RuntimeException("Loan agreement with UUID already exists");
            }
        }

        // 2) Build new entity
        LoanAgreement agreement = new LoanAgreement();
        agreement.setAgreementUUID(req.getAgreementUUID());
        agreement.setLoanProductType(req.getLoanProductType());
        agreement.setInterestRate(req.getInterestRate());
        agreement.setLoanServiceFees(req.getLoanServiceFees());
        agreement.setLoanAmount(req.getLoanAmount());
        agreement.setInstallments(req.getInstallments());
        agreement.setLoanCurrency(req.getLoanCurrency());
        agreement.setEnumLoanAgreementStatus(LoanAgreementStatus.ACTIVE);
        agreement.setLoanVersion(0L);


        // 3) Persist
        LoanAgreement saved = agreementRepo.save(agreement);
        LoanExecution execution = executionRepo.save(executionRepo.findByAgreementUUID(saved.getAgreementUUID()).get());
        // 4) Write an outbox event
        OutboxLoanEvent event = new OutboxLoanEvent();
        event.setAggregateType("LOAN_AGREEMENT");
        event.setAggregateId(saved.getAgreementUUID());
        event.setEventType("CREATED");
        event.setPayload(toJson(saved));  // store entire entity as JSON
        outboxRepo.save(event);

        // 5) Convert entity => response DTO
        return toLoanResponseDto(saved, execution, "all");
    }

    @Transactional
    public LoanResponseDto updateLoan(String loanId, LoanUpdateRequestDto updateRequest) {
        // 1) Find existing entity
        var existingOpt = agreementRepo.findByAgreementUUID(loanId);
        if (existingOpt.isEmpty()) {
            throw new IllegalArgumentException("Loan not found");
        }
        var agreement = existingOpt.get();

        // 2) Check concurrency
        if (!agreement.getLoanVersion().equals(updateRequest.getLoanVersion())) {
            throw new IllegalStateException("Concurrency conflict: version mismatch");
        }

        // 3) Update fields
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


        // etc. for distribution

        // 4) Because of @Version annotation, JPA will auto-increment loanVersion at commit
        //    or you can manually increment if you're not relying on JPA's versioning
        // e.g. agreement.setLoanVersion(agreement.getLoanVersion() + 1);

        LoanAgreement updated = agreementRepo.save(agreement);
        LoanExecution execution = new LoanExecution(agreement.getAgreementUUID(), agreement.getEnumLoanAgreementStatus().PREPARED);

        // Publish update
        kafkaTemplate.send("general-transactions-loans",
                "LoanUpdated: " + updated.getAgreementUUID());
        kafkaTemplate.send("general-transactions-loan-execution",
                "ExecutionPrepared: " + execution.getExecutionUUID());
        // Return updated response
        return toLoanResponseDto(updated, execution, "all");
    }
    @Transactional
    public LoanResponseDto fetchLoanDetails(String loanId, String objectType) {
        var agreementOpt = agreementRepo.findByAgreementUUID(loanId);
        if (agreementOpt.isEmpty()) {
            throw new IllegalArgumentException("Loan not found");
        }

        var executionOpt = executionRepo.findByExecutionUUID(loanId);
        if (executionOpt.isEmpty()) {
            throw new IllegalArgumentException("Execution not found");
        }

        var agreement = agreementOpt.get();
        var execution = executionOpt.get();
        // Convert to DTO, controlling which sub-objects are included
        return toLoanResponseDto(agreement, execution, objectType);
    }

    // Example for DELETE (if needed)
    @Transactional
    public void deleteLoan(String loanId) {
        var agreementOpt = agreementRepo.findByAgreementUUID(loanId);
        if (agreementOpt.isEmpty()) {
            throw new IllegalArgumentException("Loan not found");
        }
        var agreement = agreementOpt.get();
        agreementRepo.delete(agreement);

        // Loan event
        OutboxLoanEvent event = new OutboxLoanEvent();
        event.setAggregateType("LOAN_AGREEMENT");
        event.setAggregateId(agreement.getAgreementUUID());
        event.setEventType(agreement.getEnumLoanAgreementStatus().name());
        event.setPayload(toJson(agreement));
        outboxRepo.save(event);
    }

    // Convert your entity to JSON
    private String toJson(LoanAgreement entity) {
        try {
            return objectMapper.writeValueAsString(entity);
        } catch (Exception e) {
            throw new RuntimeException("JSON conversion error", e);
        }
    }

    // Build  LoanResponseDto

    private LoanResponseDto toLoanResponseDto(LoanAgreement loanAgreementEntity, LoanExecution execEntity, String objectType) {
        // Build sub-objects conditionally
        LoanResponseDto.LoanResponseDtoBuilder builder = LoanResponseDto.builder()
                .loanVersion(loanAgreementEntity.getLoanVersion());

        // By default or if "agreement" requested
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
                    .disbursementDate(execEntity.getDisbursementDate().toString())
                    .build());
        }



        return builder.build();
    }
}
