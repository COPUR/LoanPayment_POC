package com.alico.loanservice.service;

import com.alico.loanservice.dto.LoanRequestDto;
import com.alico.loanservice.dto.LoanResponseDto;
import com.alico.loanservice.dto.LoanUpdateRequestDto;
import com.alico.loanservice.entity.LoanAgreement;
import com.alico.loanservice.entity.LoanAgreementStatus;
import com.alico.loanservice.outbox.events.OutboxLoanEvent;
import com.alico.loanservice.outbox.repo.OutboxEventRepository;
import com.alico.loanservice.repository.LoanAgreementRepository;
import jakarta.transaction.Transactional;
import org.springframework.stereotype.Service;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.Optional;

@Service
public class LoanService {

    private final LoanAgreementRepository agreementRepo;
    private final OutboxEventRepository outboxRepo;
    private final ObjectMapper objectMapper;

    public LoanService(LoanAgreementRepository agreementRepo,
                       OutboxEventRepository outboxRepo,
                       ObjectMapper objectMapper) {
        this.agreementRepo = agreementRepo;
        this.outboxRepo = outboxRepo;
        this.objectMapper = objectMapper;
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

        // 4) Write an outbox event
        OutboxLoanEvent event = new OutboxLoanEvent();
        event.setAggregateType("LOAN_AGREEMENT");
        event.setAggregateId(saved.getAgreementUUID());
        event.setEventType("CREATED");
        event.setPayload(toJson(saved));  // store entire entity as JSON
        outboxRepo.save(event);

        // 5) Convert entity => response DTO
        return toLoanResponseDto(saved, "agreement");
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

        // Optional: update execution or redistribution subfields if provided
        if (updateRequest.getExecutionStatus() != null) {
            agreement.setEnumLoanAgreementStatus(updateRequest.getExecutionStatus());
        }
        if (updateRequest.getInstallmentAmountList() != null) {
            agreement.setInstallmentAmountList(updateRequest.getInstallmentAmountList());
        }
        // etc. for distribution

        // 4) Because of @Version annotation, JPA will auto-increment loanVersion at commit
        //    or you can manually increment if you're not relying on JPA's versioning
        // e.g. agreement.setLoanVersion(agreement.getLoanVersion() + 1);

        LoanAgreement updated = agreementRepo.save(agreement);

        // Publish update
        kafkaTemplate.send("general-transactions",
                "LoanUpdated: " + updated.getAgreementUUID());

        // Return updated response
        return toLoanResponseDto(updated, "all");
    }
    @Transactional
    public LoanResponseDto fetchLoanDetails(String loanId, String objectType) {
        var agreementOpt = agreementRepo.findByAgreementUUID(loanId);
        if (agreementOpt.isEmpty()) {
            throw new IllegalArgumentException("Loan not found");
        }
        var agreement = agreementOpt.get();

        // Convert to DTO, controlling which sub-objects are included
        return toLoanResponseDto(agreement, objectType);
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

        // Outbox event
        OutboxEvent event = new OutboxEvent();
        event.setAggregateType("LOAN_AGREEMENT");
        event.setAggregateId(agreement.getAgreementUUID());
        event.setEventType("DELETED");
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

    private LoanResponseDto toLoanResponseDto(LoanAgreement entity, String objectType) {
        // Build sub-objects conditionally
        LoanResponseDto.LoanResponseDtoBuilder builder = LoanResponseDto.builder()
                .loanVersion(entity.getLoanVersion());

        // By default or if "agreement" requested
        if ("agreement".equalsIgnoreCase(objectType) || "all".equalsIgnoreCase(objectType)) {
            builder.agreement(LoanResponseDto.AgreementDto.builder()
                    .agreementUUID(entity.getAgreementUUID())
                    .loanProductType(entity.getLoanProductType())
                    .interestRate(entity.getInterestRate())
                    .loanServiceFees(entity.getLoanServiceFees())
                    .monetaryAmount(entity.getMonetaryAmount())
                    .installments(entity.getInstallments())
                    .createdAt(entity.getCreatedAt())
                    .build());
        }

        if ("execution".equalsIgnoreCase(objectType) || "all".equalsIgnoreCase(objectType)) {
            builder.execution(LoanResponseDto.ExecutionDto.builder()
                    .executionUUID(entity.getExecutionUUID())
                    .status(entity.getExecutionStatus())
                    .installmentAmountList(entity.getInstallmentAmountList())
                    .installmentDateList(entity.getInstallmentDateList())
                    .disbursementDate(entity.getDisbursementDate())
                    .build());
        }

        if ("redistribution".equalsIgnoreCase(objectType) || "all".equalsIgnoreCase(objectType)) {
            builder.redistribution(LoanResponseDto.RedistributionDto.builder()
                    .redistributionUUID(entity.getRedistributionUUID())
                    .redistributionType(entity.getRedistributionType())
                    .details(entity.getRedistributionDetails())
                    .build());
        }

        return builder.build();
    }
}
}