package com.alico.gateway.auth.filter;

import com.alico.gateway.auth.service.TokenQuotaService;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import reactor.core.publisher.Mono;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class PostRequestFilterTest {

    @Test
    void filtersSuccessfulQuotaRoutesAndSkipsNonQuotaOrErrors() {
        TokenQuotaService quotaService = mock(TokenQuotaService.class);
        PostRequestFilter filter = new PostRequestFilter(quotaService);
        GatewayFilterChain chain = exchange -> Mono.empty();

        assertEquals(Ordered.LOWEST_PRECEDENCE - 1, filter.getOrder());

        MockServerWebExchange non2xx = MockServerWebExchange.from(MockServerHttpRequest.get("/loan/1").build());
        non2xx.getResponse().setStatusCode(HttpStatus.BAD_REQUEST);
        filter.filter(non2xx, chain).block();
        verifyNoInteractions(quotaService);

        MockServerWebExchange oidc = MockServerWebExchange.from(MockServerHttpRequest.get("/oidc/info").build());
        oidc.getResponse().setStatusCode(HttpStatus.OK);
        filter.filter(oidc, chain).block();
        verifyNoInteractions(quotaService);

        MockServerWebExchange noAuth = MockServerWebExchange.from(MockServerHttpRequest.get("/loan/1").build());
        noAuth.getResponse().setStatusCode(HttpStatus.OK);
        filter.filter(noAuth, chain).block();
        verifyNoInteractions(quotaService);

        MockServerWebExchange validExhausted = MockServerWebExchange.from(
                MockServerHttpRequest.get("/loan/1").header("Authorization", "Bearer tok1").build());
        validExhausted.getResponse().setStatusCode(HttpStatus.OK);
        when(quotaService.checkAndDecrementQuota("tok1", validExhausted)).thenReturn(false);
        filter.filter(validExhausted, chain).block();
        verify(quotaService).checkAndDecrementQuota("tok1", validExhausted);
    }
}
