package com.alico.paymentexecution.outbox;

import com.alico.paymentexecution.domain.OutboxEvent;
import com.alico.paymentexecution.repository.OutboxEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.TimeUnit;

@Component
public class PaymentExecutionOutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(PaymentExecutionOutboxRelay.class);

    private final OutboxEventRepository outboxRepo;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final String outboxMode;
    private final int batchSize;
    private final String topic;

    public PaymentExecutionOutboxRelay(
            OutboxEventRepository outboxRepo,
            KafkaTemplate<String, String> kafkaTemplate,
            @Value("${lp.outbox.mode:skip-locked}") String outboxMode,
            @Value("${lp.outbox.batch-size:50}") int batchSize,
            @Value("${lp.outbox.topic:payment-execution-events}") String topic) {
        this.outboxRepo = outboxRepo;
        this.kafkaTemplate = kafkaTemplate;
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
        List<OutboxEvent> batch = outboxRepo.claimPendingBatchForUpdateSkipLocked(batchSize);
        if (batch.isEmpty()) {
            return 0;
        }
        List<Long> batchIds = batch.stream().map(OutboxEvent::getId).toList();
        String currentEventId = null;
        try {
            for (OutboxEvent event : batch) {
                currentEventId = event.getEventId();
                kafkaTemplate.send(topic, event.getAggregateId(), event.getPayloadJson())
                        .get(5, TimeUnit.SECONDS);
            }
            outboxRepo.markBatchPublished(batchIds);
            return batch.size();
        } catch (Exception ex) {
            outboxRepo.releaseClaimedBatch(batchIds);
            throw new IllegalStateException("Kafka publish failed for eventId=" + currentEventId, ex);
        }
    }
}
