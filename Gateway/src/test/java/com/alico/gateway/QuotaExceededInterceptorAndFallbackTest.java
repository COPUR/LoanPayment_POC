package com.alico.gateway;

import com.alico.gateway.auth.controller.FallbackController;
import com.alico.gateway.auth.filter.QuotaExceededInterceptor;
import com.alico.gateway.auth.service.AuditLogService;
import com.alico.gateway.auth.service.TokenQuotaService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class QuotaExceededInterceptorAndFallbackTest {

    @Test
    void quotaInterceptorHandlesNonQuotaMissingBearerValidQuotaExhaustedQuotaAndErrors() {
        TokenQuotaService quotaService = mock(TokenQuotaService.class);
        AuditLogService auditLogService = mock(AuditLogService.class);
        GatewayFilterChain chain = mock(GatewayFilterChain.class);
        when(chain.filter(any())).thenReturn(Mono.empty());

        QuotaExceededInterceptor interceptor =
                new QuotaExceededInterceptor(quotaService, auditLogService, new ObjectMapper());
        assertThat(interceptor.getOrder()).isNotZero();

        // Non-quota path skips check
        var oidcEx = MockServerWebExchange.from(MockServerHttpRequest.get("/oidc/login").build());
        interceptor.filter(oidcEx, chain).block();
        verify(quotaService, never()).getQuota(any());

        // Missing Bearer header passes through
        var anonEx = MockServerWebExchange.from(MockServerHttpRequest.get("/api/v1/loan/1").build());
        interceptor.filter(anonEx, chain).block();
        verify(quotaService, never()).getQuota(any());

        // Available quota passes through
        when(quotaService.getQuota("good-jwt")).thenReturn(10);
        var okEx = MockServerWebExchange.from(MockServerHttpRequest.get("/api/v1/loan/1")
                .header("Authorization", "Bearer good-jwt").build());
        interceptor.filter(okEx, chain).block();
        verify(chain, times(3)).filter(any());

        // Exhausted quota short-circuits with 402 + audit event
        when(quotaService.getQuota("empty-jwt")).thenReturn(0);
        when(quotaService.getSub("empty-jwt")).thenReturn("alice");
        when(quotaService.getQuotaResetTime("alice")).thenReturn(java.time.LocalDateTime.now().plusHours(1));
        var blockedEx = MockServerWebExchange.from(MockServerHttpRequest.get("/api/v1/payment/loan/submit-payment")
                .header("Authorization", "Bearer empty-jwt").build());
        interceptor.filter(blockedEx, chain).block();
        assertThat(blockedEx.getResponse().getStatusCode()).isEqualTo(HttpStatus.PAYMENT_REQUIRED);
        verify(auditLogService).logQuotaExceeded(blockedEx, "alice");

        // Quota lookup error fails open cleanly
        when(quotaService.getQuota("err-jwt")).thenThrow(new RuntimeException("redis down"));
        var errEx = MockServerWebExchange.from(MockServerHttpRequest.get("/api/v1/loan/2")
                .header("Authorization", "Bearer err-jwt").build());
        interceptor.filter(errEx, chain).block();
        verify(chain, times(4)).filter(any());
    }

    @Test
    void fallbackControllerReturns503ForAllServices() {
        FallbackController controller = new FallbackController();

        assertThatThrownBy(() -> controller.loanServiceFallback().block())
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThatThrownBy(() -> controller.paymentServiceFallback().block())
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThatThrownBy(() -> controller.bankWideServiceFallback().block())
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThatThrownBy(() -> controller.genericServiceFallback("custom").block())
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    }
}
