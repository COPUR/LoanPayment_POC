package com.alico.gateway.auth.filter;

import com.alico.gateway.auth.config.GatewaySecurityConfig;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.lang.Nullable;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Optional;

@Configuration
public class AuthAuthzLoggingFilter {

    private final ReactiveJwtDecoder jwtDecoder;
    private final KafkaProducer<String, String> kafkaProducer;
    private final String auditTopic;

    private static final List<String> PUBLIC_PREFIXES = List.of(
            "/oidc/",
            "/actuator/health",
            "/actuator/info",
            "/actuator/prometheus",
            "/v3/api-docs"
    );

    public AuthAuthzLoggingFilter(ReactiveJwtDecoder jwtDecoder,
                                  @Nullable KafkaProducer<String, String> kafkaProducer,
                                  @Value("${kafka.auditTopic:gateway-audit}") String auditTopic) {
        this.jwtDecoder = jwtDecoder;
        this.auditTopic = auditTopic;
        this.kafkaProducer = kafkaProducer;
    }

    @Bean
    public WebFilter authzLoggingFilter() {
        return (exchange, chain) -> {
            String path = exchange.getRequest().getURI().getPath();
            if (PUBLIC_PREFIXES.stream().anyMatch(path::startsWith)) {
                return chain.filter(exchange);
            }

            String authHeader = exchange.getRequest().getHeaders().getFirst("Authorization");
            if (authHeader == null || !authHeader.startsWith("Bearer ")) {
                return unauthorizedResponse(exchange);
            }

            String token = authHeader.substring(7);
            return jwtDecoder.decode(token)
                    .map(Optional::of)
                    .onErrorReturn(Optional.empty())
                    .flatMap(optJwt -> {
                        if (optJwt.isEmpty()) {
                            return unauthorizedResponse(exchange);
                        }
                        var jwt = optJwt.get();
                        if (kafkaProducer != null) {
                            String sub = jwt.getSubject() != null ? jwt.getSubject() : "unknown";
                            List<String> roles = GatewaySecurityConfig.extractRoles(jwt);
                            String logMsg = "Authenticated user=" + sub + " roles=" + String.join(",", roles)
                                    + " path=" + path;
                            kafkaProducer.send(new ProducerRecord<>(auditTopic, sub, logMsg));
                        }
                        return chain.filter(exchange);
                    });
        };
    }

    private Mono<Void> unauthorizedResponse(ServerWebExchange exchange) {
        exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
        return exchange.getResponse().setComplete();
    }
}
