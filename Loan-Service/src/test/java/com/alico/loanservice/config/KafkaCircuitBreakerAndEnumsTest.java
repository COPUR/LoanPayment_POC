package com.alico.loanservice.config;

import com.alico.loanservice.entity.LoanCurrency;
import com.alico.loanservice.entity.LoanExecutionStatus;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.client.circuitbreaker.CircuitBreaker;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.kafka.core.KafkaTemplate;

import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class KafkaCircuitBreakerAndEnumsTest {

    @Test
    @SuppressWarnings("unchecked")
    void sendsWithCircuitBreakerAndFallsBackCleanlyOnFailure() {
        KafkaTemplate<String, String> template = mock(KafkaTemplate.class);
        CircuitBreakerFactory<?, ?> factory = mock(CircuitBreakerFactory.class);
        CircuitBreaker cb = new CircuitBreaker() {
            @Override
            public <T> T run(Supplier<T> toRun, Function<Throwable, T> fallback) {
                try {
                    return toRun.get();
                } catch (Throwable t) {
                    return fallback.apply(t);
                }
            }
        };
        when(factory.create("kafkaCircuitBreaker")).thenReturn(cb);

        CompletableFuture okFuture = new CompletableFuture<>();
        okFuture.complete(null);
        when(template.send("t1", "k1", "m1")).thenReturn(okFuture);

        KafkaServiceWithCircuitBreaker svc = new KafkaServiceWithCircuitBreaker(template, factory);
        svc.sendMessageWithCircuitBreaker("t1", "k1", "m1");
        verify(template).send("t1", "k1", "m1");

        CompletableFuture failFuture = new CompletableFuture<>();
        failFuture.completeExceptionally(new RuntimeException("kafka down"));
        when(template.send("t1", "k2", "m2")).thenReturn(failFuture);
        svc.sendMessageWithCircuitBreaker("t1", "k2", "m2");

        when(template.send("t1", "k3", "m3")).thenThrow(new RuntimeException("sync fail"));
        svc.sendMessageWithCircuitBreaker("t1", "k3", "m3");

        assertThat(LoanCurrency.values()).contains(LoanCurrency.USD, LoanCurrency.EUR);
        assertThat(LoanExecutionStatus.values()).isNotEmpty();
    }
}
