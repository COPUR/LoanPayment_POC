package com.alico.generaltransactionservices.entity;

import com.alico.generaltransactionservices.model.EventSchema;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.networknt.schema.JsonSchema;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SpecVersion;
import com.networknt.schema.ValidationMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Validates event messages against predefined JSON schemas.
 * This ensures that all events have the correct structure before processing.
 */
@Component
public class EventSchemaValidator {
    
    private static final Logger log = LoggerFactory.getLogger(EventSchemaValidator.class);
    
    private final ObjectMapper objectMapper;
    private final EventSchemaRegistry schemaRegistry;
    
    public EventSchemaValidator(ObjectMapper objectMapper, EventSchemaRegistry schemaRegistry) {
        this.objectMapper = objectMapper;
        this.schemaRegistry = schemaRegistry;
    }
    
    /**
     * Validates an event message against its schema.
     * 
     * @param eventType the type of event
     * @param eventJson the event message as JSON string
     * @return validation result
     */
    public ValidationResult validate(String eventType, String eventJson) {
        try {
            // Get schema for this event type
            EventSchema eventSchema = schemaRegistry.getSchema(eventType);
            if (eventSchema == null) {
                return ValidationResult.error("No schema found for event type: " + eventType);
            }
            
            // Parse the event JSON
            JsonNode eventNode = objectMapper.readTree(eventJson);
            
            // Create JSON schema validator
            JsonSchemaFactory factory = JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V7);
            JsonSchema schema = factory.getSchema(eventSchema.getSchemaJson());
            
            // Validate
            Set<ValidationMessage> validationMessages = schema.validate(eventNode);
            
            if (!validationMessages.isEmpty()) {
                // Schema validation failed
                String errors = validationMessages.stream()
                        .map(ValidationMessage::getMessage)
                        .collect(Collectors.joining(", "));
                
                log.warn("Event schema validation failed for type {}: {}", eventType, errors);
                return ValidationResult.error(errors);
            }
            
            // Validation passed
            return ValidationResult.success();
            
        } catch (IOException e) {
            log.error("Error parsing event JSON for type: {}", eventType, e);
            return ValidationResult.error("Error parsing event JSON: " + e.getMessage());
        } catch (Exception e) {
            log.error("Error validating event schema for type: {}", eventType, e);
            return ValidationResult.error("Error validating event: " + e.getMessage());
        }
    }
    
    /**
     * Result of schema validation.
     */
    public static class ValidationResult {
        private final boolean valid;
        private final String error;
        
        private ValidationResult(boolean valid, String error) {
            this.valid = valid;
            this.error = error;
        }
        
        public static ValidationResult success() {
            return new ValidationResult(true, null);
        }
        
        public static ValidationResult error(String error) {
            return new ValidationResult(false, error);
        }
        
        public boolean isValid() {
            return valid;
        }
        
        public String getError() {
            return error;
        }
    }
}
