package com.alico.loanservice.kafka;

import com.alico.loanservice.service.LoanUpdateProcessor;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class LoanUpdateListener {

    private static final Logger log = LoggerFactory.getLogger(LoanUpdateListener.class);

    private final LoanUpdateProcessor updateProcessor;

    public LoanUpdateListener(LoanUpdateProcessor updateProcessor) {
        this.updateProcessor = updateProcessor;
    }

    @KafkaListener(topics = "loan-updates", groupId = "loan-service-consumer-group")
    public void onLoanUpdateEvent(ConsumerRecord<String, String> record) {
        String key = record.key();
        String eventJson = record.value();

        log.info("Received loan-update event, key={}, payload={}", key, eventJson);

        try {
            updateProcessor.processLoanUpdateEvent(eventJson);
        } catch (RuntimeException e) {
            log.error("Failed to process loan-update event for key={}. Payload={}", key, eventJson, e);
            throw e;
        } catch (Exception e) {
            log.error("Failed to process loan-update event for key={}. Payload={}", key, eventJson, e);
            throw new IllegalStateException("Failed to process loan-update event for key=" + key, e);
        }
    }
}
