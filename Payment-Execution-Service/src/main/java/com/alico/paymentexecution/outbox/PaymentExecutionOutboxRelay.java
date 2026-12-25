package com.alico.paymentexecution.outbox;

import com.alico.paymentexecution.domain.OutboxEvent;
import com.alico.paymentexecution.repository.OutboxEventRepository;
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
public class PaymentExecutionOutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(PaymentExecutionOutboxRelay.class);

    private final OutboxEventRepository outboxRepo;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final TransactionTemplate transactionTemplate;
    private final String outboxMode;
    private final int batchSize;
    private final String topic;

    public PaymentExecutionOutboxRelay(
            OutboxEventRepository outboxRepo,
            KafkaTemplate<String, String> kafkaTemplate,
            String outboxMode,
            int batchSize,
            String topic) {
        this(outboxRepo, kafkaTemplate, null, outboxMode, batchSize, topic);
    }

    @Autowired
    public PaymentExecutionOutboxRelay(
            OutboxEventRepository outboxRepo,
            KafkaTemplate<String, String> kafkaTemplate,
            @Autowired(required = false) TransactionTemplate transactionTemplate,
            @Value("${lp.outbox.mode:skip-locked}") String outboxMode,
            @Value("${lp.outbox.batch-size:50}") int batchSize,
            @Value("${lp.outbox.topic:payment-execution-events}") String topic) {
        this.outboxRepo = outboxRepo;
        this.kafkaTemplate = kafkaTemplate;
        this.transactionTemplate = transactionTemplate;
        this.outboxMode = outboxMode;
        this.batchSize = batchSize;
        this.topic = topic;
    }

    @Scheduled(fixedRate = 5000)
    public int publishOutboxEvents() {
        if ("debezium".equalsIgnoreCase(outboxMode)) {
            log.debug("Debezium CDC mode active; skipping poller");
            return 0;
        }
        List<OutboxEvent> batch = claimPendingBatch();
        int publishedCount = 0;
        for (OutboxEvent event : batch) {
            try {
                kafkaTemplate.send(topic, event.getAggregateId(), event.getPayloadJson())
                        .get(5, TimeUnit.SECONDS);
                markPublished(event);
                publishedCount++;
            } catch (Exception ex) {
                throw new IllegalStateException("Kafka publish failed for eventId=" + event.getEventId(), ex);
            }
        }
        return publishedCount;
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
}
