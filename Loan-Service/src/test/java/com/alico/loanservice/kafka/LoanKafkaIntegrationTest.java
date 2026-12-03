package com.alico.loanservice.kafka;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.annotation.EnableKafka;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import scala.collection.Map;
import scala.collection.MapOps;

import static org.assertj.core.api.Assertions.assertThat;

/// 
/// Integration test demonstrating usage of the EmbeddedKafkaBroker interface.
///  
@SpringBootTest
@EnableKafka
@EmbeddedKafka(
        partitions = 1,
        topics = { "loan-topic" },
        brokerProperties = {
                "listeners=PLAINTEXT://localhost:0",
                "port=0"
        }
)
class LoanServiceKafkaIntegrationTest {

    @Autowired
    private EmbeddedKafkaBroker embeddedKafka;

    /// 
/// We typically configure a KafkaTemplate bean in our test config or main config,
/// pointing to the embedded broker. Alternatively, you can manually create one here.
///      
    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @AfterEach
    void tearDown() {
        // If desired, clean up or do embeddedKafka.doSomething()
        // embeddedKafka.destroy() is automatically called after the context closes
    }

    @Test
    void testEmbeddedKafkaBroker_sendMessageAndConsume() {
        // Arrange
        String topic = "loan-topic";
        String message = "Hello, Embedded Kafka!";

        // Act: send a message
        kafkaTemplate.send(new ProducerRecord<>(topic, "key1", message));
        // Assert: read message using KafkaTestUtils.getSingleRecord
        ConsumerRecord<String, String> record = null;
        // KafkaTestUtils.getSingleRecord(
           //     embeddedKafka.getBrokersAsString(),
             //   topic,
               // 1000
        //);

        assertThat(record).isNotNull();
        assertThat(record.value()).isEqualTo(message);
    }
}