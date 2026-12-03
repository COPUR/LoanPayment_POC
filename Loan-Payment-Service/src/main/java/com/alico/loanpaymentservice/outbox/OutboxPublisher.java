package com.alico.loanpaymentservice.outbox;

import com.alico.loanpaymentservice.outbox.repo.OutboxEventRepository;
import com.alico.loanpaymentservice.outbox.events.OutboxEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/// 
/// A schedular job that runs every few seconds, picks up unprocessed events,
/// publishes them to the appropriate topic(s), and marks them as published.
/// A scheduled job reliably publishes them to:
/// 	•	general-transactions-loanpayment for logging / event streaming / ELK consumption.
/// 	•	loan-updates to notify the loan service that a new payment or arrangement update has occurred.
/// If the Kafka broker is down, the outbox rows remain unpublished and are retried until success. This ensures you never lose events or produce them out-of-transaction.
///  
@Component
public class OutboxPublisher {

    private final OutboxEventRepository outboxRepo;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    public OutboxPublisher(OutboxEventRepository outboxRepo,
                           KafkaTemplate<String, String> kafkaTemplate,
                           ObjectMapper objectMapper) {
        this.outboxRepo = outboxRepo;
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
    }

    @Scheduled(fixedRate = 5000)
    @Transactional
    public void publishOutboxEvents() {
        // Find all events not published yet
        List<OutboxEvent> events = outboxRepo.findByPublishedFalse();
        for (OutboxEvent event : events) {
            try {
                // Decide which topic to publish based on aggregateType or eventType
                String topic = decideTopic(event);
                // Potentially set a Kafka key ( aggregateId)
                String key = event.getAggregateId();

                kafkaTemplate.send(topic, key, event.getPayloadJson()).toCompletableFuture()
                    .whenComplete((result, ex) -> {
                        if (ex == null) {
                            // success
                            event.setPublished(true);
                            outboxRepo.save(event);
                        } else {
                            // if we fail, throw so entire transaction for this batch is rolled back
                            throw new RuntimeException("Kafka publish failed", ex);
                        }
                    });
            } catch (Exception ex) {
                // If any single event fails, this method's transaction will rollback,
                // leaving the event "unpublished" for next time
                throw new RuntimeException("Error publishing outbox event", ex);
            }
        }
    }

    private String decideTopic(OutboxEvent event) {
        // Example logic:
        // "PAYMENT_ARRANGEMENT" / "PAYMENT_TX" => "general-transactions-loanpayment"
        // "LOAN_UPDATE" => "loan-updates"
        switch (event.getAggregateType()) {
            case "PAYMENT_ARRANGEMENT":
            case "PAYMENT_TX":
                return "general-transactions-loanpayment";

            case "LOAN_UPDATE":
                return "loan-updates";

            default:
                return "general-transactions-loanpayment"; // fallback
        }
    }
}