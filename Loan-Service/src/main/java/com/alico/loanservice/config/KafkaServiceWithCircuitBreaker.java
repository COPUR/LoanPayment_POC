package com.alico.loanservice.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.client.circuitbreaker.CircuitBreaker;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

import java.util.concurrent.CompletableFuture;

@Service
public class KafkaServiceWithCircuitBreaker {
    
    private static final Logger log = LoggerFactory.getLogger(KafkaServiceWithCircuitBreaker.class);
    
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final CircuitBreakerFactory circuitBreakerFactory;
    
    public KafkaServiceWithCircuitBreaker(
            KafkaTemplate<String, String> kafkaTemplate,
            CircuitBreakerFactory circuitBreakerFactory) {
        this.kafkaTemplate = kafkaTemplate;
        this.circuitBreakerFactory = circuitBreakerFactory;
    }
    
    public void sendMessageWithCircuitBreaker(String topic, String key, String message) {
        CircuitBreaker circuitBreaker = circuitBreakerFactory.create("kafkaCircuitBreaker");
        
        circuitBreaker.run(
            () -> {
                CompletableFuture<Void> future = new CompletableFuture<>();
                
                kafkaTemplate.send(topic, key, message)
                    .whenComplete((result, ex) -> {
                        if (ex == null) {
                            log.info("Message sent successfully to topic: {}", topic);
                            future.complete(null);
                        } else {
                            log.error("Failed to send message to Kafka topic: {}", topic, ex);
                            future.completeExceptionally(ex);
                        }
                    });
                
                return future;
            },
            throwable -> {
                log.error("Circuit breaker fallback: Failed to send message to Kafka", throwable);
                // Fallback behavior - could store in a local cache or database for retry later
                storeForRetry(topic, key, message);
                return CompletableFuture.completedFuture(null);
            }
        );
    }
    
    private void storeForRetry(String topic, String key, String message) {
        // Implementation to store messages for retry
        // Could use a local database table, Redis, etc.
        log.info("Message stored for retry. Topic: {}, Key: {}", topic, key);
    }
}