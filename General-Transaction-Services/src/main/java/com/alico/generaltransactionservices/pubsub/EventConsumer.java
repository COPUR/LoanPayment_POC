package com.alico.generaltransactionservices.pubsub;

import com.alico.generaltransactionservices.domain.model.Event;
import com.alico.generaltransactionservices.domain.port.out.EventRepositoryPort;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class EventConsumer {

    private final EventRepositoryPort eventRepo;

    public EventConsumer(EventRepositoryPort eventRepo) {
        this.eventRepo = eventRepo;
    }

    @KafkaListener(topics = {"general-transactions", "payment-events"}, groupId = "general-transaction-consumer")
    public void listen(String message) {
        // For a real system, parse JSON to identify eventType, key, etc.
        // e.g. { "eventType": "PaymentInitiated", "key": "tx-123", "payload": {...} }
        // For simplicity, we just store the message as payload
        System.out.println("Received event: " + message);

        Event event = new Event();
        event.setEventType("UNKNOWN"); // or parse from message
        event.setPayload(message);
        event.initialize();
        eventRepo.save(event);

        // a logic with call saga or compensation if needed
        //  compansation : find the original PaymentInitiated event(s)
        //    List<EventEntity> events = eventRepo.findByEventKey(transactionKey);
        //    for (EventEntity e : events) {
        //    eventProducer.publish("rollback-events", rollbackJson);
    }
}