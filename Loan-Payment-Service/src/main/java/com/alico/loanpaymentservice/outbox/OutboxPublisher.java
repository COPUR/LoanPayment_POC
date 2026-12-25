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
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.concurrent.TimeUnit;

@Component
public class OutboxPublisher {

    private static final Logger log = LoggerFactory.getLogger(OutboxPublisher.class);

    private final OutboxEventRepository outboxRepo;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactionTemplate;
    private final String outboxMode;
    private final int batchSize;

    @Autowired
    public OutboxPublisher(OutboxEventRepository outboxRepo,
                           KafkaTemplate<String, String> kafkaTemplate,
                           ObjectMapper objectMapper,
                           @Autowired(required = false) TransactionTemplate transactionTemplate,
                           @Value("${lp.outbox.mode:skip-locked}") String outboxMode,
                           @Value("${lp.outbox.batch-size:50}") int batchSize) {
        this.outboxRepo = outboxRepo;
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.transactionTemplate = transactionTemplate;
        this.outboxMode = outboxMode;
        this.batchSize = batchSize;
    }

    public OutboxPublisher(OutboxEventRepository outboxRepo,
                           KafkaTemplate<String, String> kafkaTemplate,
                           ObjectMapper objectMapper,
                           String outboxMode,
                           int batchSize) {
        this(outboxRepo, kafkaTemplate, objectMapper, null, outboxMode, batchSize);
    }

    public OutboxPublisher(OutboxEventRepository outboxRepo,
                           KafkaTemplate<String, String> kafkaTemplate,
                           ObjectMapper objectMapper) {
        this(outboxRepo, kafkaTemplate, objectMapper, null, "skip-locked", 50);
    }

    @Scheduled(fixedRate = 5000)
    public void publishOutboxEvents() {
        if ("debezium".equalsIgnoreCase(outboxMode)) {
            log.debug("Debezium CDC mode active; skipping poller");
            return;
        }
        List<OutboxEvent> events = claimPendingBatch();
        for (OutboxEvent event : events) {
            try {
                String topic = decideTopic(event);
                String key = event.getAggregateId();
                kafkaTemplate.send(topic, key, event.getPayloadJson()).get(5, TimeUnit.SECONDS);
                markPublished(event);
            } catch (Exception ex) {
                throw new RuntimeException("Error publishing outbox event", ex);
            }
        }
    }

    private List<OutboxEvent> claimPendingBatch() {
        if (transactionTemplate == null) {
            return outboxRepo.findPendingBatchForUpdateSkipLocked(batchSize);
        }
        List<OutboxEvent> claimed = transactionTemplate.execute(
                status -> outboxRepo.findPendingBatchForUpdateSkipLocked(batchSize));
        return claimed != null ? claimed : List.of();
    }

    private void markPublished(OutboxEvent event) {
        if (transactionTemplate == null) {
            event.setPublished(true);
            outboxRepo.save(event);
            return;
        }
        transactionTemplate.executeWithoutResult(status -> {
            event.setPublished(true);
            outboxRepo.save(event);
        });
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
