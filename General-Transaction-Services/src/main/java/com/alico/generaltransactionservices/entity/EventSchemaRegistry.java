package com.alico.generaltransactionservices.entity;

import com.alico.generaltransactionservices.domain.model.EventSchema;
import com.alico.generaltransactionservices.domain.port.out.EventSchemaRepositoryPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/// 
/// Registry of event schemas.
/// This manages the schemas used for validating events.
///  
@Service
public class EventSchemaRegistry {
    
    private static final Logger log = LoggerFactory.getLogger(EventSchemaRegistry.class);
    
    private final EventSchemaRepositoryPort repository;
    private final Map<String, String> defaultSchemas = new HashMap<>();
    
    public EventSchemaRegistry(EventSchemaRepositoryPort repository) {
        this.repository = repository;
        
        // Load default schemas from classpath resources
        loadDefaultSchemas();
    }
    
    /// 
/// Gets the schema for the specified event type.
/// First checks the database, then falls back to default schemas.
/// @param eventType the event type
/// @return the schema, or null if not found
///      
    @Cacheable(value = "eventSchemas", key = "#eventType")
    public EventSchema getSchema(String eventType) {
        // Try to get from database
        Optional<EventSchema> schema = repository.findByEventType(eventType);
        if (schema.isPresent()) {
            return schema.get();
        }
        
        // Fall back to default schema
        String defaultSchema = defaultSchemas.get(eventType);
        if (defaultSchema != null) {
            EventSchema eventSchema = new EventSchema();
            eventSchema.setEventType(eventType);
            eventSchema.setVersion("1.0");
            eventSchema.setSchemaJson(defaultSchema);
            return eventSchema;
        }
        
        // Not found
        return null;
    }
    
    /// 
/// Loads default schemas from classpath resources.
///      
    private void loadDefaultSchemas() {
        try {
            // Load payment event schema
            loadDefaultSchema("PaymentSubmitted", "/schemas/payment-submitted-schema.json");
            
            // Load loan update event schema
            loadDefaultSchema("LoanUpdated", "/schemas/loan-updated-schema.json");
            
            // Load generic transaction event schema
            loadDefaultSchema("Transaction", "/schemas/transaction-schema.json");
            
        } catch (Exception e) {
            log.error("Error loading default schemas", e);
        }
    }
    
    /// 
/// Loads a default schema from a classpath resource.
///      
    private void loadDefaultSchema(String eventType, String resourcePath) throws IOException {
        try (InputStream is = getClass().getResourceAsStream(resourcePath)) {
            if (is == null) {
                log.warn("Schema resource not found: {}", resourcePath);
                return;
            }
            
            String schema = new String(is.readAllBytes(), StandardCharsets.UTF_8);
            defaultSchemas.put(eventType, schema);
            log.info("Loaded default schema for event type: {}", eventType);
        }
    }
}
