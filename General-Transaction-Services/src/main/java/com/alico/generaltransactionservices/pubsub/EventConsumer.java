package com.alico.generaltransactionservices.pubsub;

import com.alico.generaltransactionservices.entity.EventEntity;
import com.alico.generaltransactionservices.repository.EventRepository;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class EventConsumer {

    private final EventRepository eventRepo;

    public EventConsumer(EventRepository eventRepo) {
        this.eventRepo = eventRepo;
    }

    @KafkaListener(topics = {"general-transactions", "payment-events"}, groupId = "general-transaction-consumer")
    public void listen(String message) {
        // For a real system, parse JSON to identify eventType, key, etc.
        // e.g. { "eventType": "PaymentInitiated", "key": "tx-123", "payload": {...} }
        // For simplicity, we just store the message as payload
        System.out.println("Received event: " + message);

        EventEntity event = new EventEntity();
        event.setEventType("UNKNOWN"); // or parse from message
        event.setPayload(message);
        eventRepo.save(event);

        // a logic with call saga or compensation if needed
        //  compansation : find the original PaymentInitiated event(s)
        //    List<EventEntity> events = eventRepo.findByEventKey(transactionKey);
        //    for (EventEntity e : events) {
        //    eventProducer.publish("rollback-events", rollbackJson);
    }
}