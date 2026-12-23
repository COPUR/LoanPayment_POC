package com.alico.generaltransactionservices.entity;

import com.alico.generaltransactionservices.model.EventSchema;
import com.alico.generaltransactionservices.pubsub.EventConsumer;
import com.alico.generaltransactionservices.pubsub.EventProducer;
import com.alico.generaltransactionservices.repository.EventRepository;
import com.alico.generaltransactionservices.repository.EventSchemaRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

class EventSchemaValidationAndProducerTest {

    @Test
    void validatesJsonEventsAgainstDbSchemasAndRejectsInvalidOrMissingSchemas() {
        EventSchemaRepository schemaRepo = mock(EventSchemaRepository.class);
        EventSchema schema = new EventSchema();
        schema.setEventType("PaymentSubmitted");
        schema.setVersion("1.0");
        schema.setSchemaJson("""
                {
                  "$schema": "http://json-schema.org/draft-07/schema#",
                  "type": "object",
                  "required": ["txId", "amount"],
                  "properties": {
                    "txId": { "type": "string" },
                    "amount": { "type": "number" }
                  }
                }
                """);
        when(schemaRepo.findByEventType("PaymentSubmitted")).thenReturn(Optional.of(schema));
        when(schemaRepo.findByEventType("UnknownType")).thenReturn(Optional.empty());

        EventSchemaRegistry registry = new EventSchemaRegistry(schemaRepo);
        EventSchemaValidator validator = new EventSchemaValidator(new ObjectMapper(), registry);

        assertThat(validator.validate("PaymentSubmitted", "{\"txId\":\"tx-1\",\"amount\":500.0}").isValid()).isTrue();
        var invalidField = validator.validate("PaymentSubmitted", "{\"txId\":\"tx-1\"}");
        assertThat(invalidField.isValid()).isFalse();
        assertThat(invalidField.getError()).contains("amount");

        var missingSchema = validator.validate("UnknownType", "{\"a\":1}");
        assertThat(missingSchema.isValid()).isFalse();
        assertThat(missingSchema.getError()).contains("No schema found");

        var badJson = validator.validate("PaymentSubmitted", "{not-json");
        assertThat(badJson.isValid()).isFalse();
        assertThat(badJson.getError()).contains("Error parsing event JSON");

        EventSchema broken = new EventSchema();
        broken.setEventType("Broken");
        broken.setSchemaJson("{not-a-valid-schema");
        when(schemaRepo.findByEventType("Broken")).thenReturn(Optional.of(broken));
        var brokenResult = validator.validate("Broken", "{}");
        assertThat(brokenResult.isValid()).isFalse();
    }

    @Test
    @SuppressWarnings("unchecked")
    void eventProducerPublishesAndConsumerHandlesAggregateFallbackAndRejectsBlankOrArray() {
        KafkaTemplate<String, String> template = mock(KafkaTemplate.class);
        EventProducer producer = new EventProducer(template);
        producer.publish("general-transactions-loanpayment", "{\"eventType\":\"CREATED\"}");
        verify(template).send("general-transactions-loanpayment", "{\"eventType\":\"CREATED\"}");

        EventRepository eventRepo = mock(EventRepository.class);
        EventConsumer consumer = new EventConsumer(eventRepo);
        consumer.listen("{\"aggregateType\":\"PAYMENT_TX\"}");
        verify(eventRepo).save(argThat(e -> "PAYMENT_TX".equals(e.getEventType())));

        assertThatThrownBy(() -> consumer.listen("   ")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> consumer.listen("[1, 2, 3]")).isInstanceOf(IllegalArgumentException.class);
    }
}
