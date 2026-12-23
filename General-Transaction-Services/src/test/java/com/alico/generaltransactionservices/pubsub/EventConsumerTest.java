package com.alico.generaltransactionservices.pubsub;

import com.alico.generaltransactionservices.repository.EventRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.annotation.KafkaListener;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class EventConsumerTest {

    @Test
    void consumerSubscribesToAlignedLoanAndPaymentTopicsAndRejectsMalformedPayloads() throws Exception {
        Method listenMethod = EventConsumer.class.getMethod("listen", String.class);
        KafkaListener listener = listenMethod.getAnnotation(KafkaListener.class);
        List<String> topics = Arrays.asList(listener.topics());

        assertTrue(topics.stream().anyMatch(t -> t.contains("general-transactions-loanpayment")),
                "Must subscribe to general-transactions-loanpayment");
        assertTrue(topics.stream().anyMatch(t -> t.contains("general-transactions-loans")),
                "Must subscribe to general-transactions-loans");

        EventRepository repo = mock(EventRepository.class);
        EventConsumer consumer = new EventConsumer(repo, new ObjectMapper());
        assertThrows(IllegalArgumentException.class, () -> consumer.listen("not-valid-json"));
    }
}
