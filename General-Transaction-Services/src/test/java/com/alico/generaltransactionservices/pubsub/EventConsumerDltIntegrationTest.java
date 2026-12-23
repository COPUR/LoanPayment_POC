package com.alico.generaltransactionservices.pubsub;

import com.alico.generaltransactionservices.AbstractPostgresTest;
import com.alico.generaltransactionservices.repository.EventRepository;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.MessageListenerContainer;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.kafka.test.utils.ContainerTestUtils;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@EmbeddedKafka(partitions = 1, topics = {
        "general-transactions-loanpayment",
        "general-transactions-loans",
        "general-transactions-loans.DLT",
        "general-transactions-loan-execution",
        "general-transactions",
        "payment-events"
})
class EventConsumerDltIntegrationTest extends AbstractPostgresTest {

    @Autowired
    private EmbeddedKafkaBroker embeddedKafka;
    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;
    @Autowired
    private EventRepository eventRepo;
    @Autowired
    private KafkaListenerEndpointRegistry endpointRegistry;

    @DynamicPropertySource
    static void registerKafkaProps(DynamicPropertyRegistry registry) {
        registry.add("spring.kafka.bootstrap-servers",
                () -> System.getProperty("spring.embedded.kafka.brokers"));
    }

    @BeforeEach
    void setUp() {
        eventRepo.deleteAll();
        for (MessageListenerContainer container : endpointRegistry.getListenerContainers()) {
            ContainerTestUtils.waitForAssignment(container, 5 * embeddedKafka.getPartitionsPerTopic());
        }
    }

    @Test
    void consumesValidAlignedTopicEventAndRoutesMalformedPayloadToDlt() throws Exception {
        String validJson = "{\"eventType\":\"LOAN_UPDATED\",\"agreementUUID\":\"agr-100\"}";
        kafkaTemplate.send(new ProducerRecord<>("general-transactions-loans", "agr-100", validJson)).get();

        long deadline = System.currentTimeMillis() + 10_000L;
        while (System.currentTimeMillis() < deadline && eventRepo.count() == 0) {
            Thread.sleep(100L);
        }
        assertThat(eventRepo.findAll())
                .anySatisfy(e -> assertThat(e.getEventType()).isEqualTo("LOAN_UPDATED"));

        Map<String, Object> dltProps = KafkaTestUtils.consumerProps("gts-dlt-verifier", "true", embeddedKafka);
        dltProps.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        try (Consumer<String, String> dltConsumer = new DefaultKafkaConsumerFactory<>(
                dltProps, new StringDeserializer(), new StringDeserializer()).createConsumer()) {
            embeddedKafka.consumeFromAnEmbeddedTopic(dltConsumer, "general-transactions-loans.DLT");
            kafkaTemplate.send(new ProducerRecord<>("general-transactions-loans", "bad-1", "not-valid-json")).get();

            ConsumerRecord<String, String> dltRecord =
                    KafkaTestUtils.getSingleRecord(dltConsumer, "general-transactions-loans.DLT", Duration.ofSeconds(10));
            assertThat(dltRecord.value()).isEqualTo("not-valid-json");
        }
    }
}
