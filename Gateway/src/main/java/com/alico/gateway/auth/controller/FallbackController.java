package com.alico.gateway.auth.controller;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.Map;

/**
 * Controller that handles fallback responses when downstream services are unavailable
 */
@RestController
@RequestMapping("/fallback")
public class FallbackController {

    private static final Logger log = LoggerFactory.getLogger(FallbackController.class);
    
    /**
     * Generic fallback handler for loan service
     */
    @RequestMapping(value = "/loan/**", produces = MediaType.APPLICATION_JSON_VALUE)
    public Mono<Map<String, Object>> loanServiceFallback() {
        log.warn("Loan service fallback triggered");
        
        Map<String, Object> response = new HashMap<>();
        response.put("status", "error");
        response.put("message", "Loan service is currently unavailable");
        response.put("code", "SERVICE_UNAVAILABLE");
        
        return Mono.just(response)
                .doOnNext(res -> {
                    throw new ResponseStatusException(
                            HttpStatus.SERVICE_UNAVAILABLE, 
                            "Loan service is currently unavailable");
                });
    }
    
    /**
     * Generic fallback handler for payment service
     */
    @RequestMapping(value = "/payment/**", produces = MediaType.APPLICATION_JSON_VALUE)
    public Mono<Map<String, Object>> paymentServiceFallback() {
        log.warn("Payment service fallback triggered");
        
        Map<String, Object> response = new HashMap<>();
        response.put("status", "error");
        response.put("message", "Payment service is currently unavailable");
        response.put("code", "SERVICE_UNAVAILABLE");
        
        return Mono.just(response)
                .doOnNext(res -> {
                    throw new ResponseStatusException(
                            HttpStatus.SERVICE_UNAVAILABLE, 
                            "Payment service is currently unavailable");
                });
    }
    
    /**
     * Generic fallback handler for bank-wide services
     */
    @RequestMapping(value = "/bankwide/**", produces = MediaType.APPLICATION_JSON_VALUE)
    public Mono<Map<String, Object>> bankWideServiceFallback() {
        log.warn("Bank-Wide service fallback triggered");
        
        Map<String, Object> response = new HashMap<>();
        response.put("status", "error");
        response.put("message", "Bank-Wide service is currently unavailable");
        response.put("code", "SERVICE_UNAVAILABLE");
        
        return Mono.just(response)
                .doOnNext(res -> {
                    throw new ResponseStatusException(
                            HttpStatus.SERVICE_UNAVAILABLE, 
                            "Bank-Wide service is currently unavailable");
                });
    }
    
    /**
     * Generic fallback handler for any service
     */
    @RequestMapping(value = "/{service}/**", produces = MediaType.APPLICATION_JSON_VALUE)
    public Mono<Map<String, Object>> genericServiceFallback(@PathVariable String service) {
        log.warn("{} service fallback triggered", service);
        
        Map<String, Object> response = new HashMap<>();
        response.put("status", "error");
        response.put("message", service + " service is currently unavailable");
        response.put("code", "SERVICE_UNAVAILABLE");
        
        return Mono.just(response)
                .doOnNext(res -> {
                    throw new ResponseStatusException(
                            HttpStatus.SERVICE_UNAVAILABLE, 
                            service + " service is currently unavailable");
                });
    }
}