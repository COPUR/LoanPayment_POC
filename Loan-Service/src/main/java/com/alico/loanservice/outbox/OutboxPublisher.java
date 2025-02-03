package com.alico.loanservice.outbox;

import com.alico.loanservice.outbox.events.OutboxLoanEvent;
import com.alico.loanservice.outbox.repo.OutboxEventRepository;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Component
public class OutboxPublisher {

    private final OutboxEventRepository outboxRepo;
    private final KafkaTemplate<String, String> kafkaTemplate;

    public OutboxPublisher(OutboxEventRepository outboxRepo, KafkaTemplate<String, String> kafkaTemplate) {
        this.outboxRepo = outboxRepo;
        this.kafkaTemplate = kafkaTemplate;
    }

    /**
     * Runs every 5 seconds.
     * If Kafka send fails, the transaction is rolled back, so
     * the event remains unpublished for retry next time.
     */
    @Scheduled(fixedRate = 5000)
    @Transactional
    public void publishOutboxEvents() {
        List<OutboxLoanEvent> events = outboxRepo.findByPublishedFalse();
        for (OutboxLoanEvent event : events) {
            // The key is the entity's aggregateId, so all changes for the same loan
            // go to the same Kafka partition.
            kafkaTemplate.send(
                    "general-transactions",
                    event.getAggregateId(),
                    event.getPayload()//https://docs.spring.io/spring-kafka/reference/kafka/sending-messages.html
            ).whenComplete((result, ex) -> {
                if (ex == null) {
                    // On success, mark as published
                    event.setPublished(true);
                    outboxRepo.save(event);
                } else {
                    // On failure, throw to rollback transaction => remains unpublished
                    throw new RuntimeException("Kafka publish failed", ex);
                }
            });
        }
    }
}
