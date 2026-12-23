package com.alico.loanpaymentservice.outbox;

import com.alico.loanpaymentservice.outbox.events.OutboxEvent;
import com.alico.loanpaymentservice.outbox.repo.OutboxEventRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.concurrent.TimeUnit;

@Component
public class OutboxPublisher {

    private static final Logger log = LoggerFactory.getLogger(OutboxPublisher.class);

    private final OutboxEventRepository outboxRepo;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final String outboxMode;
    private final int batchSize;

    @Autowired
    public OutboxPublisher(OutboxEventRepository outboxRepo,
                           KafkaTemplate<String, String> kafkaTemplate,
                           ObjectMapper objectMapper,
                           @Value("${lp.outbox.mode:skip-locked}") String outboxMode,
                           @Value("${lp.outbox.batch-size:50}") int batchSize) {
        this.outboxRepo = outboxRepo;
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.outboxMode = outboxMode;
        this.batchSize = batchSize;
    }

    public OutboxPublisher(OutboxEventRepository outboxRepo,
                           KafkaTemplate<String, String> kafkaTemplate,
                           ObjectMapper objectMapper) {
        this(outboxRepo, kafkaTemplate, objectMapper, "skip-locked", 50);
    }

    @Scheduled(fixedRate = 5000)
    @Transactional
    public void publishOutboxEvents() {
        if ("debezium".equalsIgnoreCase(outboxMode)) {
            log.debug("Debezium CDC mode active; skipping poller");
            return;
        }
        List<OutboxEvent> events = outboxRepo.findPendingBatchForUpdateSkipLocked(batchSize);
        for (OutboxEvent event : events) {
            try {
                String topic = decideTopic(event);
                String key = event.getAggregateId();
                kafkaTemplate.send(topic, key, event.getPayloadJson()).get(5, TimeUnit.SECONDS);
                event.setPublished(true);
                outboxRepo.save(event);
            } catch (Exception ex) {
                throw new RuntimeException("Error publishing outbox event", ex);
            }
        }
    }

    private String decideTopic(OutboxEvent event) {
        switch (event.getAggregateType()) {
            case "PAYMENT_ARRANGEMENT":
            case "PAYMENT_TX":
                return "general-transactions-loanpayment";
            case "LOAN_UPDATE":
                return "loan-updates";
            default:
                return "general-transactions-loanpayment";
        }
    }
}
