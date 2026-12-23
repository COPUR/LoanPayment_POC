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
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@SpringBootTest(classes = GatewayApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient(timeout = "10000")
class GatewayIntegrationTest {

    private static HttpServer downstreamServer;
    private static volatile String lastDownstreamPath;

    @BeforeAll
    static void startDownstreamStub() throws IOException {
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
    }

    @DynamicPropertySource
    static void registerDownstreamProperties(DynamicPropertyRegistry registry) {
        registry.add("services.loan.url",
                () -> "http://127.0.0.1:" + downstreamServer.getAddress().getPort());
        registry.add("services.payment.url",
                () -> "http://127.0.0.1:" + downstreamServer.getAddress().getPort());
    }

    @Autowired
    private WebTestClient webTestClient;

    @Autowired
    private JwtTokenService tokenService;

    @MockBean
    private KafkaProducer<String, String> mockKafkaProducer;

    @MockBean
    private RedisTemplate<String, JwtTokenService.TokenRecord> redisTemplate;

    @MockBean(name = "reactiveLongRedisTemplate")
    private ReactiveRedisTemplate<String, Long> reactiveLongRedisTemplate;

    @MockBean(name = "reactiveRedisObjectTemplate")
    private ReactiveRedisTemplate<String, Object> reactiveRedisObjectTemplate;

    private final Map<String, JwtTokenService.TokenRecord> store = new ConcurrentHashMap<>();

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setup() {
        Mockito.reset(mockKafkaProducer);
        store.clear();

        ValueOperations<String, JwtTokenService.TokenRecord> valueOps = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get(anyString())).thenAnswer(inv -> store.get(inv.<String>getArgument(0)));
        doAnswer(inv -> {
            store.put(inv.getArgument(0), inv.getArgument(1));
            return null;
        }).when(valueOps).set(anyString(), any(JwtTokenService.TokenRecord.class));
        when(redisTemplate.expire(anyString(), anyLong(), any(TimeUnit.class))).thenReturn(true);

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
    void testAuthorizedRequest() {
        String sub = "testUser";
        String[] roles = { "customer" };
        String token = tokenService.getOrCreateToken(sub, roles);

        webTestClient.get().uri("/loan/123")
                .header("Authorization", "Bearer " + token)
                .exchange()
                .expectStatus().isOk();

        webTestClient.get().uri("/api/v1/loan/123")
                .header("Authorization", "Bearer " + token)
                .exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.path").isEqualTo("/api/v1/loan/123");

        webTestClient.get().uri("/api/v1/payment/loan/arrangement/arr-1")
                .header("Authorization", "Bearer " + token)
                .exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.path").isEqualTo("/api/v1/payment/loan/arrangement/arr-1");

        webTestClient.post().uri("/fallback/payment/test")
                .header("Authorization", "Bearer " + token)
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

        webTestClient.get().uri("/loan/123")
                .header("Authorization", "Bearer invalid.jwt.token")
                .exchange()
                .expectStatus().isUnauthorized();

        Mockito.verify(mockKafkaProducer, Mockito.atLeastOnce())
                .send(argThat(record -> record.value() != null && record.value().contains("AUTH_FAILURE")), any());
    }
}
