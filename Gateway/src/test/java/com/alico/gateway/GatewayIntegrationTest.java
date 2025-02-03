package com.alico.gateway;

import com.alico.gateway.auth.JwtTokenService;
import com.alico.gateway.filter.AuthAndLoggingFilter;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.*;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.cloud.gateway.test.support.AutoConfigureWebGateway;
import org.springframework.test.web.reactive.server.WebTestClient;

import static org.mockito.ArgumentMatchers.any;

@SpringBootTest(classes = GatewayApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
@AutoConfigureWebGateway
class GatewayIntegrationTest {

    @Autowired
    private WebTestClient webTestClient;

    @Autowired
    private JwtTokenService tokenService;

    @MockBean
    private KafkaProducer<String, String> mockKafkaProducer;

    @BeforeEach
    void setup() {
        Mockito.reset(mockKafkaProducer);
    }

    @Test
    void testAuthorizedRequest() {
        // 1) create a token
        String sub = "testUser";
        String[] roles = { "customer" };
        String token = tokenService.getOrCreateToken(sub, roles);

        // 2) call GET /loan/123 with Bearer token
        webTestClient.get().uri("/loan/123")
            .header("Authorization", "Bearer " + token)
            .exchange()
            .expectStatus().isOk();  // means it was routed to loan-service (which might be not up, in POC we get a 200 or 404?)

        // 3) verify mockKafkaProducer was used
        Mockito.verify(mockKafkaProducer, Mockito.atLeastOnce())
            .send(Mockito.any(ProducerRecord.class));
    }

    @Test
    void testUnauthorizedRequest() {
        // no token
        webTestClient.get().uri("/loan/123")
            .exchange()
            .expectStatus().isUnauthorized();

        // or use an invalid token
        webTestClient.get().uri("/loan/123")
            .header("Authorization", "Bearer sahte.token.123")
            .exchange()
            .expectStatus().isUnauthorized();

        // ensure no Kafka logs
        Mockito.verify(mockKafkaProducer, Mockito.never())
            .send(any(ProducerRecord.class));
    }
}