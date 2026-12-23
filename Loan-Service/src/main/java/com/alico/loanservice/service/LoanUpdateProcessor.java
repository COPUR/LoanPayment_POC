package com.alico.loanservice.service;

import com.alico.loanservice.entity.LoanAgreement;
import com.alico.loanservice.entity.ProcessedLoanPaymentEvent;
import com.alico.loanservice.repository.LoanAgreementRepository;
import com.alico.loanservice.repository.ProcessedLoanPaymentEventRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class LoanUpdateProcessor {

    private static final Logger log = LoggerFactory.getLogger(LoanUpdateProcessor.class);

    private final LoanAgreementRepository loanRepo;
    private final ObjectMapper objectMapper;
    private final ProcessedLoanPaymentEventRepository processedEventRepo;
    private final Set<Long> fallbackProcessedTxIds = ConcurrentHashMap.newKeySet();

    public LoanUpdateProcessor(LoanAgreementRepository loanRepo, ObjectMapper objectMapper) {
        this(loanRepo, objectMapper, null);
    }

    @Autowired
    public LoanUpdateProcessor(
            LoanAgreementRepository loanRepo,
            ObjectMapper objectMapper,
            ProcessedLoanPaymentEventRepository processedEventRepo
    ) {
        this.loanRepo = loanRepo;
        this.objectMapper = objectMapper;
        this.processedEventRepo = processedEventRepo;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED, rollbackFor = Exception.class)
    public void processLoanUpdateEvent(String eventJson) throws Exception {
        LoanUpdateEventPayload payload = objectMapper.readValue(eventJson, LoanUpdateEventPayload.class);

        if (payload.txId() == null) {
            throw new IllegalArgumentException("txId must not be null for loan update event");
        }
        if (payload.paidAmount() == null || payload.paidAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("paidAmount must be > 0 for loan update event txId=" + payload.txId());
        }

        if (isAlreadyProcessed(payload.txId())) {
            log.info("Skipping duplicate loan-update event for txId={}, loanAgreementUUID={}",
                    payload.txId(), payload.loanAgreementUUID());
            return;
        }

        String loanAgreementUUID = payload.loanAgreementUUID();
        Optional<LoanAgreement> optLoan = loanRepo.findByAgreementUUID(loanAgreementUUID);
        if (optLoan.isEmpty()) {
            throw new IllegalStateException("Loan not found for UUID=" + loanAgreementUUID);
        }
        LoanAgreement loan = optLoan.get();

        BigDecimal currentAmount = loan.getLoanAmount() != null ? loan.getLoanAmount() : BigDecimal.ZERO;
        BigDecimal appliedReduction = payload.paidAmount().min(currentAmount.max(BigDecimal.ZERO));
        BigDecimal updatedAmount = currentAmount.subtract(appliedReduction).max(BigDecimal.ZERO);
        loan.setLoanAmount(updatedAmount);

        loanRepo.save(loan);
        markProcessed(payload.txId(), loanAgreementUUID, appliedReduction);

        log.info("Updated loan {} after payment txId={}, appliedReduction={}, remainingLoanAmount={}",
                loanAgreementUUID, payload.txId(), appliedReduction, updatedAmount);
    }

    private boolean isAlreadyProcessed(Long txId) {
        if (processedEventRepo != null) {
            return processedEventRepo.existsByTxId(txId);
        }
        return fallbackProcessedTxIds.contains(txId);
    }

    private void markProcessed(Long txId, String loanAgreementUUID, BigDecimal appliedAmount) {
        if (txId == null) {
            return;
        }
        if (processedEventRepo != null) {
            processedEventRepo.save(new ProcessedLoanPaymentEvent(txId, loanAgreementUUID, appliedAmount));
        } else {
            fallbackProcessedTxIds.add(txId);
        }
    }

    public static record LoanUpdateEventPayload(
            String loanAgreementUUID,
            Long txId,
            String arrangementUUID,
            BigDecimal paidAmount
    ) {}
}
