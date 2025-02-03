package com.alico.gateway;

import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class GatewayRoutesConfig {

    @Bean
    public RouteLocator customRouteLocator(RouteLocatorBuilder builder) {
        return builder.routes()
                // Route to Loan Service
                .route("loan-service", r -> r
                        .path("/loan/**")
                        .filters(f -> f.stripPrefix(1)) // optional
                        .uri("http://localhost:8081"))

                // Route to Payment Service
                .route("payment-service", r -> r
                        .path("/payment/**")
                        .filters(f -> f.stripPrefix(1))
                        .uri("http://localhost:8083"))

                .build();
    }
}