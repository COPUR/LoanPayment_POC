package com.alico.loanservice.kafka;

import com.alico.loanservice.AbstractPostgresTest;
import com.alico.loanservice.entity.LoanAgreement;
import com.alico.loanservice.entity.LoanAgreementStatus;
import com.alico.loanservice.entity.LoanCurrency;
import com.alico.loanservice.repository.LoanAgreementRepository;
import com.alico.loanservice.repository.ProcessedLoanPaymentEventRepository;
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

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@EmbeddedKafka(partitions = 1, topics = { "loan-updates", "loan-updates.DLT" })
class LoanUpdateDltIntegrationTest extends AbstractPostgresTest {

    @Autowired
    private EmbeddedKafkaBroker embeddedKafka;
    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;
    @Autowired
    private LoanAgreementRepository loanRepo;
    @Autowired
    private ProcessedLoanPaymentEventRepository processedRepo;
    @Autowired
    private KafkaListenerEndpointRegistry endpointRegistry;

    @DynamicPropertySource
    static void registerKafkaProps(DynamicPropertyRegistry registry) {
        registry.add("spring.kafka.bootstrap-servers",
                () -> System.getProperty("spring.embedded.kafka.brokers"));
    }

    @BeforeEach
    void setUp() {
        processedRepo.deleteAll();
        loanRepo.deleteAll();
        for (MessageListenerContainer container : endpointRegistry.getListenerContainers()) {
            ContainerTestUtils.waitForAssignment(container, embeddedKafka.getPartitionsPerTopic());
        }
    }

    @Test
    void processesValidLoanUpdateOnceWithJpaPersistenceAndRoutesPoisonPillToDlt() throws Exception {
        LoanAgreement agreement = new LoanAgreement();
        agreement.setAgreementUUID("agr-dlt-1");
        agreement.setLoanAmount(new BigDecimal("5000.00"));
        agreement.setInstallments(12);
        agreement.setLoanProductType("PERSONAL");
        agreement.setInterestRate(new BigDecimal("5.00"));
        agreement.setLoanServiceFees(BigDecimal.ZERO);
        agreement.setEnumLoanAgreementStatus(LoanAgreementStatus.ACTIVE);
        agreement.setLoanCurrency(LoanCurrency.USD);
        loanRepo.save(agreement);

        String validEvent = "{\"loanAgreementUUID\":\"agr-dlt-1\",\"txId\":9001,\"arrangementUUID\":\"arr-1\",\"paidAmount\":750.00}";
        kafkaTemplate.send(new ProducerRecord<>("loan-updates", "agr-dlt-1", validEvent)).get();
        kafkaTemplate.send(new ProducerRecord<>("loan-updates", "agr-dlt-1", validEvent)).get();

        long deadline = System.currentTimeMillis() + 10_000L;
        while (System.currentTimeMillis() < deadline && !processedRepo.existsByTxId(9001L)) {
            Thread.sleep(100L);
        }
        Thread.sleep(300L);

        assertThat(processedRepo.existsByTxId(9001L)).isTrue();
        LoanAgreement updated = loanRepo.findByAgreementUUID("agr-dlt-1").orElseThrow();
        assertThat(updated.getLoanAmount()).isEqualByComparingTo("4250.00");

        // Poison pill (null txId / missing paidAmount) routes directly to loan-updates.DLT
        Map<String, Object> dltProps = KafkaTestUtils.consumerProps("loan-dlt-verifier", "true", embeddedKafka);
        dltProps.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        try (Consumer<String, String> dltConsumer = new DefaultKafkaConsumerFactory<>(
                dltProps, new StringDeserializer(), new StringDeserializer()).createConsumer()) {
            embeddedKafka.consumeFromAnEmbeddedTopic(dltConsumer, "loan-updates.DLT");
            String poison = "{\"loanAgreementUUID\":\"agr-dlt-1\",\"arrangementUUID\":\"arr-1\"}";
            kafkaTemplate.send(new ProducerRecord<>("loan-updates", "agr-dlt-1", poison)).get();

            ConsumerRecord<String, String> dltRecord =
                    KafkaTestUtils.getSingleRecord(dltConsumer, "loan-updates.DLT", Duration.ofSeconds(10));
            assertThat(dltRecord.value()).isEqualTo(poison);
        }
    }
}
