package com.alico.gateway.auth.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ServerWebExchange;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Service for comprehensive audit logging of gateway activity
 */
@Service
public class AuditLogService {

    private static final Logger log = LoggerFactory.getLogger(AuditLogService.class);
    
    private final KafkaProducer<String, String> kafkaProducer;
    private final String auditTopic;
    private final ObjectMapper objectMapper;
    
    public AuditLogService(
            @Nullable KafkaProducer<String, String> kafkaProducer,
            @Value("${kafka.audit.topic:gateway-audit}") String auditTopic,
            ObjectMapper objectMapper) {
        this.kafkaProducer = kafkaProducer;
        this.auditTopic = auditTopic;
        this.objectMapper = objectMapper;
    }
    
    /**
     * Log successful authentication
     */
    public void logAuthSuccess(ServerWebExchange exchange, String username, String[] roles) {
        Map<String, Object> eventData = createBaseEventData(exchange, "AUTH_SUCCESS");
        eventData.put("username", username);
        eventData.put("roles", roles);
        
        publishAuditEvent(username, eventData);
        log.info("Authentication success: user={}, path={}", 
                username, exchange.getRequest().getURI().getPath());
    }
    
    /**
     * Log authentication failure
     */
    public void logAuthFailure(ServerWebExchange exchange, String reason) {
        Map<String, Object> eventData = createBaseEventData(exchange, "AUTH_FAILURE");
        eventData.put("reason", reason);
        
        publishAuditEvent("anonymous", eventData);
        log.warn("Authentication failure: reason={}, path={}", 
                reason, exchange.getRequest().getURI().getPath());
    }
    
    /**
     * Log rate limit exceeded
     */
    public void logRateLimitExceeded(ServerWebExchange exchange, String clientIp) {
        Map<String, Object> eventData = createBaseEventData(exchange, "RATE_LIMIT_EXCEEDED");
        eventData.put("clientIp", clientIp);
        
        publishAuditEvent(clientIp, eventData);
        log.warn("Rate limit exceeded: ip={}, path={}", 
                clientIp, exchange.getRequest().getURI().getPath());
    }
    
    /**
     * Log quota exceeded
     */
    public void logQuotaExceeded(ServerWebExchange exchange, String username) {
        Map<String, Object> eventData = createBaseEventData(exchange, "QUOTA_EXCEEDED");
        eventData.put("username", username);
        
        publishAuditEvent(username, eventData);
        log.warn("API quota exceeded: user={}, path={}", 
                username, exchange.getRequest().getURI().getPath());
    }
    
    /**
     * Log successful API call with quota decrement
     */
    public void logSuccessfulApiCall(ServerWebExchange exchange, String username, int remainingQuota) {
        Map<String, Object> eventData = createBaseEventData(exchange, "API_SUCCESS");
        eventData.put("username", username);
        eventData.put("remainingQuota", remainingQuota);
        
        publishAuditEvent(username, eventData);
        log.info("Successful API call: user={}, path={}, remainingQuota={}", 
                username, exchange.getRequest().getURI().getPath(), remainingQuota);
    }
    
    /**
     * Create base event data common to all audit logs
     */
    private Map<String, Object> createBaseEventData(ServerWebExchange exchange, String eventType) {
        ServerHttpRequest request = exchange.getRequest();
        
        Map<String, Object> eventData = new HashMap<>();
        eventData.put("eventId", UUID.randomUUID().toString());
        eventData.put("timestamp", Instant.now().toString());
        eventData.put("eventType", eventType);
        eventData.put("path", request.getURI().getPath());
        eventData.put("method", request.getMethod().toString());
        eventData.put("clientIp", getClientIp(request));
        eventData.put("userAgent", request.getHeaders().getFirst("User-Agent"));
        
        // Additional request identifiers
        eventData.put("requestId", exchange.getRequest().getId());
        
        return eventData;
    }
    
    /**
     * Extract client IP from request, handling proxies
     */
    private String getClientIp(ServerHttpRequest request) {
        String xForwardedFor = request.getHeaders().getFirst("X-Forwarded-For");
        return xForwardedFor != null ? xForwardedFor.split(",")[0].trim() : "unknown";
    }
    
    /**
     * Publish event to Kafka
     */
    private void publishAuditEvent(String key, Map<String, Object> eventData) {
        if (kafkaProducer == null) {
            return;
        }
        try {
            String eventJson = objectMapper.writeValueAsString(eventData);
            ProducerRecord<String, String> record = new ProducerRecord<>(
                    auditTopic, key, eventJson);
            
            kafkaProducer.send(record, (metadata, exception) -> {
                if (exception != null) {
                    log.error("Failed to publish audit event: {}", exception.getMessage());
                }
            });
        } catch (Exception e) {
            log.error("Error serializing audit event: {}", e.getMessage());
        }
    }
}