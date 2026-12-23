package com.alico.gateway;

import com.alico.gateway.auth.JwtTokenService;
import com.sun.net.httpserver.HttpServer;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.redis.core.ReactiveRedisTemplate;
import org.springframework.data.redis.core.ReactiveValueOperations;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@SpringBootTest(classes = GatewayApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient(timeout = "10000")
class GatewayIntegrationTest {

    private static HttpServer downstreamServer;
    private static RsaJwksTestHelper jwksHelper;
    private static volatile String lastDownstreamPath;

    @BeforeAll
    static void startDownstreamStub() throws Exception {
        jwksHelper = new RsaJwksTestHelper();
        downstreamServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        downstreamServer.createContext("/", exchange -> {
            lastDownstreamPath = exchange.getRequestURI().getPath();
            byte[] body = ("{\"id\":\"123\",\"status\":\"OK\",\"path\":\"" + lastDownstreamPath + "\"}")
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });
        downstreamServer.start();
    }

    @AfterAll
    static void stopDownstreamStub() {
        if (downstreamServer != null) {
            downstreamServer.stop(0);
        }
        if (jwksHelper != null) {
            jwksHelper.close();
        }
    }

    @DynamicPropertySource
    static void registerDownstreamProperties(DynamicPropertyRegistry registry) {
        registry.add("services.loan.url",
                () -> "http://127.0.0.1:" + downstreamServer.getAddress().getPort());
        registry.add("services.payment.url",
                () -> "http://127.0.0.1:" + downstreamServer.getAddress().getPort());
        registry.add("services.currentAccount.url",
                () -> "http://127.0.0.1:" + downstreamServer.getAddress().getPort());
        registry.add("services.paymentExecution.url",
                () -> "http://127.0.0.1:" + downstreamServer.getAddress().getPort());
        registry.add("spring.security.oauth2.resourceserver.jwt.jwk-set-uri", jwksHelper::jwkSetUri);
        registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri", jwksHelper::issuerUri);
    }

    @Autowired
    private WebTestClient webTestClient;

    @MockBean
    private KafkaProducer<String, String> mockKafkaProducer;

    @MockBean
    private RedisTemplate<String, JwtTokenService.TokenRecord> redisTemplate;

    @MockBean(name = "reactiveLongRedisTemplate")
    private ReactiveRedisTemplate<String, Long> reactiveLongRedisTemplate;

    @MockBean(name = "reactiveRedisObjectTemplate")
    private ReactiveRedisTemplate<String, Object> reactiveRedisObjectTemplate;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setup() {
        Mockito.reset(mockKafkaProducer);

        ReactiveValueOperations<String, Long> reactiveLongOps = mock(ReactiveValueOperations.class);
        when(reactiveLongRedisTemplate.opsForValue()).thenReturn(reactiveLongOps);
        when(reactiveLongOps.get(anyString())).thenReturn(Mono.empty());
        when(reactiveLongOps.set(anyString(), anyLong())).thenReturn(Mono.just(true));
        when(reactiveLongRedisTemplate.expire(anyString(), any(Duration.class))).thenReturn(Mono.just(true));

        ReactiveValueOperations<String, Object> reactiveObjOps = mock(ReactiveValueOperations.class);
        when(reactiveRedisObjectTemplate.opsForValue()).thenReturn(reactiveObjOps);
        when(reactiveObjOps.get(anyString())).thenReturn(Mono.empty());
        when(reactiveObjOps.set(anyString(), any())).thenReturn(Mono.just(true));
        when(reactiveRedisObjectTemplate.expire(anyString(), any(Duration.class))).thenReturn(Mono.just(true));
    }

    @Test
    void testAuthorizedRequest() throws Exception {
        String customerToken = jwksHelper.signToken("demo-customer", List.of("CUSTOMER"));
        String officerToken = jwksHelper.signToken("demo-officer", List.of("LOAN_OFFICER"));
        String adminToken = jwksHelper.signToken("demo-admin", List.of("ADMIN"));

        webTestClient.get().uri("/loan/123")
                .header("Authorization", "Bearer " + customerToken)
                .exchange()
                .expectStatus().isOk();

        webTestClient.get().uri("/api/v1/loan/123")
                .header("Authorization", "Bearer " + customerToken)
                .exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.path").isEqualTo("/api/v1/loan/123");

        webTestClient.get().uri("/api/v1/payment/loan/arrangement/arr-1")
                .header("Authorization", "Bearer " + customerToken)
                .exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.path").isEqualTo("/api/v1/payment/loan/arrangement/arr-1");

        // CUSTOMER calling ADMIN threshold update -> 403 Forbidden
        webTestClient.post().uri("/api/v1/loan-payment/thresholds")
                .header("Authorization", "Bearer " + customerToken)
                .exchange()
                .expectStatus().isForbidden();

        // CUSTOMER calling LOAN_OFFICER loan creation -> 403 Forbidden
        webTestClient.post().uri("/api/v1/loan")
                .header("Authorization", "Bearer " + customerToken)
                .exchange()
                .expectStatus().isForbidden();

        // LOAN_OFFICER calling loan creation -> allowed (200 from stub)
        webTestClient.post().uri("/api/v1/loan")
                .header("Authorization", "Bearer " + officerToken)
                .exchange()
                .expectStatus().isOk();

        // ADMIN calling threshold update -> allowed (200 from stub)
        webTestClient.post().uri("/api/v1/loan-payment/thresholds")
                .header("Authorization", "Bearer " + adminToken)
                .exchange()
                .expectStatus().isOk();

        // CUSTOMER calling account opening -> 403 Forbidden; LOAN_OFFICER -> allowed (200 from stub)
        webTestClient.post().uri("/api/v1/accounts")
                .header("Authorization", "Bearer " + customerToken)
                .exchange()
                .expectStatus().isForbidden();
        webTestClient.post().uri("/api/v1/accounts")
                .header("Authorization", "Bearer " + officerToken)
                .exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.path").isEqualTo("/api/v1/accounts");

        // Payment execution allowed for CUSTOMER
        webTestClient.post().uri("/api/v1/payment-executions")
                .header("Authorization", "Bearer " + customerToken)
                .exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.path").isEqualTo("/api/v1/payment-executions");

        webTestClient.post().uri("/fallback/payment/test")
                .header("Authorization", "Bearer " + customerToken)
                .exchange()
                .expectStatus().isEqualTo(503);

        Mockito.verify(mockKafkaProducer, Mockito.atLeastOnce())
                .send(Mockito.any(ProducerRecord.class), any());
    }

    @Test
    void testUnauthorizedRequest() {
        webTestClient.get().uri("/loan/123")
                .exchange()
                .expectStatus().isUnauthorized();

        webTestClient.post().uri("/api/v1/accounts")
                .exchange()
                .expectStatus().isUnauthorized();

        webTestClient.post().uri("/api/v1/payment-executions")
                .exchange()
                .expectStatus().isUnauthorized();

        webTestClient.get().uri("/loan/123")
                .header("Authorization", "Bearer invalid.jwt.token")
                .exchange()
                .expectStatus().isUnauthorized();

        Mockito.verify(mockKafkaProducer, Mockito.atLeastOnce())
                .send(argThat(record -> record.value() != null && record.value().contains("AUTH_FAILURE")), any());
    }
}
