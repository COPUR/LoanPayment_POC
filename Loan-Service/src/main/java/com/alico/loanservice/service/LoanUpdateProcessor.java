package com.alico.loanservice.service;

import com.alico.loanservice.entity.LoanAgreement;
import com.alico.loanservice.repository.LoanAgreementRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Optional;

@Service
public class LoanUpdateProcessor {

    private final LoanAgreementRepository loanRepo;
    private final ObjectMapper objectMapper; // for JSON parsing

    public LoanUpdateProcessor(LoanAgreementRepository loanRepo, ObjectMapper objectMapper) {
        this.loanRepo = loanRepo;
        this.objectMapper = objectMapper;
    }

    public void processLoanUpdateEvent(String eventJson) throws Exception {
        //parsing a "LoanUpdateEventPayload"
        LoanUpdateEventPayload payload = objectMapper.readValue(eventJson, LoanUpdateEventPayload.class);

        // 1) retrieve the relevant loan
        String loanAgreementUUID = payload.loanAgreementUUID();
        Optional<LoanAgreement> optLoan = loanRepo.findByLoanAgreementUUID(loanAgreementUUID);
        if (optLoan.isEmpty()) {
            // Optionally handle unknown loan case
            throw new IllegalStateException("Loan not found for UUID=" + loanAgreementUUID);
        }
        LoanAgreement loan = optLoan.get();

        // 2) Apply updates. Maybe the event says a paymentTx was posted. You can update loan's amount.

        BigDecimal paymentAmount = BigDecimal.valueOf(1000); // parse from payload if included
        loan.setLoanAmount(loan.getLoanAmount().add(paymentAmount));
        // ... other updates

        // persist
        loanRepo.save(loan);

        // 4) Log or do any additional logic
        System.out.println("Updated loan " + loanAgreementUUID + " after event. PaymentTxId=" + payload.txId());
    }

    // Example record matching  published JSON
    public static record LoanUpdateEventPayload(
            String loanAgreementUUID,
            Long txId,
            String arrangementUUID
            // cancellationFlag ? additional
    ) {}
}