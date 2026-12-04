package com.alico.loanservice.service;

import com.alico.loanservice.entity.LoanAgreement;
import com.alico.loanservice.repository.LoanAgreementRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class LoanUpdateProcessorTest {

    @Test
    void processesLoanUpdateEventAndRejectsUnknownLoan() throws Exception {
        LoanAgreementRepository repo = mock(LoanAgreementRepository.class);
        LoanUpdateProcessor processor = new LoanUpdateProcessor(repo, new ObjectMapper());

        LoanAgreement existing = new LoanAgreement();
        existing.setAgreementUUID("agr-10");
        existing.setLoanAmount(BigDecimal.valueOf(5000));
        when(repo.findByAgreementUUID("agr-10")).thenReturn(Optional.of(existing));

        processor.processLoanUpdateEvent("{\"loanAgreementUUID\":\"agr-10\",\"txId\":42,\"arrangementUUID\":\"arr-1\"}");
        assertEquals(BigDecimal.valueOf(6000), existing.getLoanAmount());
        verify(repo).save(existing);

        when(repo.findByAgreementUUID("missing")).thenReturn(Optional.empty());
        assertThrows(IllegalStateException.class,
                () -> processor.processLoanUpdateEvent("{\"loanAgreementUUID\":\"missing\",\"txId\":1,\"arrangementUUID\":\"arr-2\"}"));
    }
}
