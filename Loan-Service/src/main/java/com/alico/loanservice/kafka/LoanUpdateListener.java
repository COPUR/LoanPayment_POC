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
            // Pass to a service class to parse and handle
            updateProcessor.processLoanUpdateEvent(eventJson);
        } catch (Exception e) {
            log.error("Failed to process loan-update event for key={}. Payload={}", key, eventJson, e);
            // you may rethrow or handle the error depending on your strategy
        }
    }
}