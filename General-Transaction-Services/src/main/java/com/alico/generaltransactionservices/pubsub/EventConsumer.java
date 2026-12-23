package com.alico.generaltransactionservices.pubsub;

import com.alico.generaltransactionservices.entity.EventEntity;
import com.alico.generaltransactionservices.repository.EventRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class EventConsumer {

    private final EventRepository eventRepo;
    private final ObjectMapper objectMapper;

    public EventConsumer(EventRepository eventRepo) {
        this(eventRepo, new ObjectMapper());
    }

    @Autowired
    public EventConsumer(EventRepository eventRepo, ObjectMapper objectMapper) {
        this.eventRepo = eventRepo;
        this.objectMapper = objectMapper;
    }

    @KafkaListener(
            topics = {
                    "${app.kafka.topics.loan-payment:general-transactions-loanpayment}",
                    "${app.kafka.topics.loans:general-transactions-loans}",
                    "${app.kafka.topics.loan-execution:general-transactions-loan-execution}",
                    "${app.kafka.topics.general:general-transactions}",
                    "${app.kafka.topics.payment-events:payment-events}"
            },
            groupId = "general-transaction-consumer"
    )
    public void listen(String message) {
        if (message == null || message.isBlank()) {
            throw new IllegalArgumentException("Kafka event payload must not be blank");
        }
        JsonNode root;
        try {
            root = objectMapper.readTree(message);
        } catch (Exception e) {
            throw new IllegalArgumentException("Malformed JSON payload received on transaction topic", e);
        }
        if (root == null || !root.isObject()) {
            throw new IllegalArgumentException("Kafka event payload must be a JSON object");
        }

        String eventType = root.hasNonNull("eventType")
                ? root.get("eventType").asText()
                : (root.hasNonNull("aggregateType") ? root.get("aggregateType").asText() : "DOMAIN_EVENT");

        EventEntity event = new EventEntity();
        event.setEventType(eventType);
        event.setPayload(message);
        eventRepo.save(event);
    }
}
