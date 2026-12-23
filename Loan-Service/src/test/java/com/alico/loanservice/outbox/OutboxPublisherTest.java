package com.alico.loanservice.outbox;

import com.alico.loanservice.outbox.events.OutboxLoanEvent;
import com.alico.loanservice.outbox.repo.OutboxEventRepository;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;

import java.util.List;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class OutboxPublisherTest {

    @Test
    @SuppressWarnings("unchecked")
    void supportsSkipLockedAndDebeziumModesCleanly() {
        OutboxEventRepository repo = mock(OutboxEventRepository.class);
        KafkaTemplate<String, String> kafka = mock(KafkaTemplate.class);

        OutboxPublisher debezium = new OutboxPublisher(repo, kafka, "debezium", 25);
        debezium.publishOutboxEvents();
        verifyNoInteractions(repo, kafka);

        OutboxLoanEvent ev = new OutboxLoanEvent();
        ev.setAggregateId("loan-1");
        ev.setPayload("{}");
        when(repo.findPendingBatchForUpdateSkipLocked(50)).thenReturn(List.of(ev));
        when(kafka.send(anyString(), anyString(), anyString())).thenReturn(CompletableFuture.completedFuture(null));

        OutboxPublisher skipLocked = new OutboxPublisher(repo, kafka);
        skipLocked.publishOutboxEvents();
        verify(kafka).send("general-transactions", "loan-1", "{}");
        verify(repo).save(ev);

        when(kafka.send(anyString(), anyString(), anyString())).thenReturn(CompletableFuture.failedFuture(new RuntimeException("down")));
        assertThatThrownBy(skipLocked::publishOutboxEvents).isInstanceOf(RuntimeException.class);
    }
}
