package com.alico.gateway.auth.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.producer.Callback;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AuditLogServiceTest {

    @Test
    @SuppressWarnings("unchecked")
    void publishesAuditEventsWithForwardedIp() {
        KafkaProducer<String, String> producer = mock(KafkaProducer.class);
        AuditLogService service = new AuditLogService(producer, "gateway-audit", new ObjectMapper());

        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/loan/123")
                        .header("X-Forwarded-For", "198.51.100.10, 10.0.0.1")
                        .header("User-Agent", "JUnit-Gateway")
                        .build()
        );

        service.logAuthSuccess(exchange, "alice", new String[]{"ROLE_USER"});
        service.logAuthFailure(exchange, "bad-token");
        service.logRateLimitExceeded(exchange, "198.51.100.10");
        service.logQuotaExceeded(exchange, "alice");
        service.logSuccessfulApiCall(exchange, "alice", 15);

        ArgumentCaptor<ProducerRecord<String, String>> captor = ArgumentCaptor.forClass(ProducerRecord.class);
        verify(producer, times(5)).send(captor.capture(), any(Callback.class));
        assertTrue(captor.getAllValues().get(0).value().contains("\"AUTH_SUCCESS\""));
        assertTrue(captor.getAllValues().get(0).value().contains("\"198.51.100.10\""));
        assertTrue(captor.getAllValues().get(1).value().contains("\"AUTH_FAILURE\""));
        assertTrue(captor.getAllValues().get(2).value().contains("\"RATE_LIMIT_EXCEEDED\""));
        assertTrue(captor.getAllValues().get(3).value().contains("\"QUOTA_EXCEEDED\""));
        assertTrue(captor.getAllValues().get(4).value().contains("\"API_SUCCESS\""));
    }

    @Test
    @SuppressWarnings("unchecked")
    void handlesNullProducerAndCallbackAndSerializationExceptions() throws Exception {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/loan/1").build());

        AuditLogService noKafka = new AuditLogService(null, "gateway-audit", new ObjectMapper());
        assertDoesNotThrow(() -> noKafka.logAuthFailure(exchange, "no-kafka"));

        KafkaProducer<String, String> producer = mock(KafkaProducer.class);
        when(producer.send(any(), any(Callback.class))).thenAnswer(inv -> {
            Callback cb = inv.getArgument(1);
            cb.onCompletion(null, new RuntimeException("broker down"));
            return null;
        });

        AuditLogService failingKafka = new AuditLogService(producer, "gateway-audit", new ObjectMapper());
        assertDoesNotThrow(() -> failingKafka.logQuotaExceeded(exchange, "bob"));

        ObjectMapper brokenMapper = mock(ObjectMapper.class);
        when(brokenMapper.writeValueAsString(any())).thenThrow(new com.fasterxml.jackson.core.JsonProcessingException("boom") {});
        AuditLogService brokenJson = new AuditLogService(producer, "gateway-audit", brokenMapper);
        assertDoesNotThrow(() -> brokenJson.logAuthSuccess(exchange, "carol", new String[]{"USER"}));
    }
}
