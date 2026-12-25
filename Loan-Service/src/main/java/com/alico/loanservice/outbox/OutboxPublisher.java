package com.alico.loanservice.outbox;

import com.alico.loanservice.outbox.events.OutboxLoanEvent;
import com.alico.loanservice.outbox.repo.OutboxEventRepository;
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
    private final TransactionTemplate transactionTemplate;
    private final String outboxMode;
    private final int batchSize;

    @Autowired
    public OutboxPublisher(OutboxEventRepository outboxRepo,
                           KafkaTemplate<String, String> kafkaTemplate,
                           @Autowired(required = false) TransactionTemplate transactionTemplate,
                           @Value("${lp.outbox.mode:skip-locked}") String outboxMode,
                           @Value("${lp.outbox.batch-size:50}") int batchSize) {
        this.outboxRepo = outboxRepo;
        this.kafkaTemplate = kafkaTemplate;
        this.transactionTemplate = transactionTemplate;
        this.outboxMode = outboxMode;
        this.batchSize = batchSize;
    }

    public OutboxPublisher(OutboxEventRepository outboxRepo,
                           KafkaTemplate<String, String> kafkaTemplate,
                           String outboxMode,
                           int batchSize) {
        this(outboxRepo, kafkaTemplate, null, outboxMode, batchSize);
    }

    public OutboxPublisher(OutboxEventRepository outboxRepo, KafkaTemplate<String, String> kafkaTemplate) {
        this(outboxRepo, kafkaTemplate, null, "skip-locked", 50);
    }

    @Scheduled(fixedRate = 5000)
    public void publishOutboxEvents() {
        if ("debezium".equalsIgnoreCase(outboxMode)) {
            log.debug("Debezium CDC mode active; skipping poller");
            return;
        }
        List<OutboxLoanEvent> events = claimPendingBatch();
        for (OutboxLoanEvent event : events) {
            try {
                kafkaTemplate.send("general-transactions", event.getAggregateId(), event.getPayload())
                        .get(5, TimeUnit.SECONDS);
                markPublished(event);
            } catch (Exception ex) {
                throw new RuntimeException("Kafka publish failed", ex);
            }
        }
    }

    private List<OutboxLoanEvent> claimPendingBatch() {
        if (transactionTemplate == null) {
            return outboxRepo.findPendingBatchForUpdateSkipLocked(batchSize);
        }
        List<OutboxLoanEvent> claimed = transactionTemplate.execute(
                status -> outboxRepo.findPendingBatchForUpdateSkipLocked(batchSize));
        return claimed != null ? claimed : List.of();
    }

    private void markPublished(OutboxLoanEvent event) {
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
}
