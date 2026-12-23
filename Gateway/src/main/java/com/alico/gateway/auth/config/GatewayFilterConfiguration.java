package com.alico.gateway.auth.config;

import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.timelimiter.TimeLimiterConfig;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.circuitbreaker.resilience4j.ReactiveResilience4JCircuitBreakerFactory;
import org.springframework.cloud.circuitbreaker.resilience4j.Resilience4JConfigBuilder;
import org.springframework.cloud.client.circuitbreaker.Customizer;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.cloud.gateway.filter.ratelimit.RedisRateLimiter;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import reactor.core.publisher.Mono;

import java.time.Duration;

/**
 * Configuration for gateway routing, rate limiting, and circuit breaking
 */
@Configuration
public class GatewayFilterConfiguration {

    @Value("${services.loan.url:http://loan-service:8082}")
    private String loanServiceUrl;
    
    @Value("${services.payment.url:http://loan-payment-service:8083}")
    private String paymentServiceUrl;
    
    @Value("${services.bankwide.url:http://bankwide-services:8081}")
    private String bankWideServicesUrl;

    @Value("${services.currentAccount.url:http://current-account-service:8084}")
    private String currentAccountServiceUrl;

    @Value("${services.paymentExecution.url:http://payment-execution-service:8085}")
    private String paymentExecutionServiceUrl;
    
    /**
     * Configure routes with circuit breakers and fallbacks
     */
    @Bean
    public RouteLocator customRouteLocator(RouteLocatorBuilder builder) {
        return builder.routes()
                // Loan Service (preserve full /api/v1/loan path for downstream LoanControllerV1)
                .route("loan-service", r -> r.path("/api/v1/loan", "/api/v1/loan/**", "/loan", "/loan/**")
                        .filters(f -> f
                                .circuitBreaker(c -> c
                                        .setName("loanServiceCircuitBreaker")
                                        .setFallbackUri("forward:/fallback/loan")))
                        .uri(loanServiceUrl))
                
                // Payment Service (preserve full /api/v1/payment and /api/v1/loan-payment paths)
                .route("payment-service", r -> r.path(
                                "/api/v1/payment", "/api/v1/payment/**", "/payment", "/payment/**",
                                "/api/v1/loan-payment", "/api/v1/loan-payment/**", "/loan-payment", "/loan-payment/**")
                        .filters(f -> f
                                .circuitBreaker(c -> c
                                        .setName("paymentServiceCircuitBreaker")
                                        .setFallbackUri("forward:/fallback/payment")))
                        .uri(paymentServiceUrl))
                
                // Bank-Wide Services
                .route("bankwide-services", r -> r.path("/auth/**", "/authorization/**", "/user/**", "/device/**")
                        .filters(f -> f
                                .circuitBreaker(c -> c
                                        .setName("bankWideServicesCircuitBreaker")
                                        .setFallbackUri("forward:/fallback/bankwide"))
                                .rewritePath("/auth/(?<segment>.*)", "/auth/${segment}")
                                .rewritePath("/user/(?<segment>.*)", "/user/${segment}")
                                .rewritePath("/device/(?<segment>.*)", "/device/${segment}"))
                        .uri(bankWideServicesUrl))
                
                // Current-Account Service (BIAN deposits/ledgers)
                .route("current-account-service", r -> r.path("/api/v1/accounts", "/api/v1/accounts/**")
                        .filters(f -> f
                                .circuitBreaker(c -> c
                                        .setName("paymentServiceCircuitBreaker")
                                        .setFallbackUri("forward:/fallback/payment")))
                        .uri(currentAccountServiceUrl))

                // Payment-Execution Service (BIAN control records + Temporal saga)
                .route("payment-execution-service", r -> r.path("/api/v1/payment-executions", "/api/v1/payment-executions/**")
                        .filters(f -> f
                                .circuitBreaker(c -> c
                                        .setName("paymentServiceCircuitBreaker")
                                        .setFallbackUri("forward:/fallback/payment")))
                        .uri(paymentExecutionServiceUrl))

                .build();
    }

    /**
     * Configure circuit breaker defaults for all routes
     */
    @Bean
    public Customizer<ReactiveResilience4JCircuitBreakerFactory> defaultCircuitBreakerCustomizer() {
        return factory -> factory.configureDefault(id -> new Resilience4JConfigBuilder(id)
                .circuitBreakerConfig(CircuitBreakerConfig.custom()
                        .slidingWindowType(CircuitBreakerConfig.SlidingWindowType.COUNT_BASED)
                        .slidingWindowSize(10)
                        .failureRateThreshold(50)
                        .waitDurationInOpenState(Duration.ofSeconds(10))
                        .permittedNumberOfCallsInHalfOpenState(5)
                        .build())
                .timeLimiterConfig(TimeLimiterConfig.custom()
                        .timeoutDuration(Duration.ofSeconds(5))
                        .build())
                .build());
    }

    /**
     * Configure Redis rate limiter for specific routes
     */
    @Bean
    public RedisRateLimiter redisRateLimiter() {
        // Configure rate limiter for 10 requests per second with a burst of 20
        return new RedisRateLimiter(10, 20);
    }

    /**
     * Resolver for rate limit key (using IP address)
     */
    @Bean
    public KeyResolver ipKeyResolver() {
        return exchange -> {
            String ip = exchange.getRequest().getRemoteAddress().getAddress().getHostAddress();
            return Mono.just(ip);
        };
    }
}