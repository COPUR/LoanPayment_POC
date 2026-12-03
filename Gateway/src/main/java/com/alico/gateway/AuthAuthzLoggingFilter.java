package com.alico.gateway;

import com.alico.gateway.auth.JwtTokenService;
import com.alico.gateway.auth.client.JWTAuthServiceClient;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import reactor.core.publisher.Mono;

import java.util.Properties;

@Configuration
public class AuthAuthzLoggingFilter {

    private final JwtTokenService tokenService;
    private final KafkaProducer<String, String> kafkaProducer;
    private final String auditTopic;

    public AuthAuthzLoggingFilter(JwtTokenService tokenService,
                                  @Value("${kafka.bootstrapServers:localhost:9092}") String bootstrapServers,
                                  @Value("${kafka.auditTopic:gateway-audit}") String auditTopic) {
        this.tokenService = tokenService;
        this.auditTopic = auditTopic;

        // Minimal Kafka producer creation
        Properties props = new Properties();
        props.put("bootstrap.servers", bootstrapServers);
        props.put("key.serializer", "org.apache.kafka.common.serialization.StringSerializer");
        props.put("value.serializer", "org.apache.kafka.common.serialization.StringSerializer");
        this.kafkaProducer = new KafkaProducer<>(props);
    }

    /// 
/// Register a WebFilter bean so it intercepts all requests.
///      
    @Bean
    public WebFilter authzLoggingFilter() {
        return (exchange, chain) -> {
            // 1) Bypass /oidc/** endpoints
            String path = exchange.getRequest().getURI().getPath();
            if (path.startsWith("/oidc/")) {
                return chain.filter(exchange);
            }

            // 2) Check Authorization header exists
            String authHeader = exchange.getRequest().getHeaders().getFirst("Authorization");
            if (authHeader == null || !authHeader.startsWith("Bearer ")) {
                return unauthorizedResponse(exchange, "Missing or invalid Authorization header");
            }

            String token = authHeader.substring(7);
            // Validate
            if (!tokenService.validateToken(token)) {
                return unauthorizedResponse(exchange, "Invalid token");
            }

            // 3) Check user roles or other logic if needed
            String sub = tokenService.getSub(token);
            String[] roles = tokenService.getRoles(token);

            // (for demonstration, we might not do advanced resource-based checks here)
            // 4) Log to Kafka
            String logMsg = "Authenticated user=" + sub + " roles=" + String.join(",", roles)
                    + " path=" + path;
            kafkaProducer.send(new ProducerRecord<>(auditTopic, sub, logMsg));

            // 5) proceed
            return chain.filter(exchange);
        };
    }

    private Mono<Void> unauthorizedResponse(ServerWebExchange exchange, String msg) {
        exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
        return exchange.getResponse().setComplete();
    }
}