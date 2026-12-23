package com.alico.loanservice.kafka;

import com.alico.loanservice.service.LoanUpdateProcessor;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;

class LoanUpdateListenerTest {

    @Test
    void rethrowsProcessingFailureForErrorHandlerAndDltInsteadOfSwallowing() throws Exception {
        LoanUpdateProcessor processor = mock(LoanUpdateProcessor.class);
        doThrow(new IllegalStateException("Loan not found")).when(processor).processLoanUpdateEvent(anyString());
        LoanUpdateListener listener = new LoanUpdateListener(processor);

        ConsumerRecord<String, String> record = new ConsumerRecord<>("loan-updates", 0, 0L, "agr-1", "{\"loanAgreementUUID\":\"agr-1\"}");
        assertThrows(RuntimeException.class, () -> listener.onLoanUpdateEvent(record));
    }
}
