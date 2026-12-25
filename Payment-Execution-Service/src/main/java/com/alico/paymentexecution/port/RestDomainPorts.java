package com.alico.paymentexecution.port;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Map;

@Component
public class RestDomainPorts implements CurrentAccountPort, ConsumerLoanPort {

    private final RestClient currentAccountClient;
    private final RestClient loanServiceClient;

    public RestDomainPorts(String currentAccountUrl, String loanServiceUrl) {
        this(currentAccountUrl, loanServiceUrl, 3000, 5000);
    }

    @Autowired
    public RestDomainPorts(
            @Value("${lp.services.current-account-url:}") String currentAccountUrl,
            @Value("${lp.services.loan-service-url:}") String loanServiceUrl,
            @Value("${lp.http.connect-timeout-ms:3000}") int connectTimeoutMs,
            @Value("${lp.http.read-timeout-ms:5000}") int readTimeoutMs) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofMillis(connectTimeoutMs));
        factory.setReadTimeout(Duration.ofMillis(readTimeoutMs));
        this.currentAccountClient = RestClient.builder()
                .baseUrl(currentAccountUrl)
                .requestFactory(factory)
                .build();
        this.loanServiceClient = RestClient.builder()
                .baseUrl(loanServiceUrl)
                .requestFactory(factory)
                .build();
    }

    @Override
    public void debitAccount(String accountId, String transactionReference, BigDecimal amount, String currency) {
        currentAccountClient.post()
                .uri("/api/v1/accounts/{accountId}/debits", accountId)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of(
                        "accountId", accountId,
                        "transactionReference", transactionReference,
                        "amount", amount,
                        "currency", currency
                ))
                .retrieve()
                .toBodilessEntity();
    }

    @Override
    public void reverseAccountDebit(String originalTransactionReference) {
        currentAccountClient.post()
                .uri("/api/v1/accounts/reversals")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("originalTransactionReference", originalTransactionReference))
                .retrieve()
                .toBodilessEntity();
    }

    @Override
    public void applyRepayment(String transactionReference, String loanAgreementUuid, String arrangementUuid, BigDecimal amount) {
        loanServiceClient.post()
                .uri("/api/v1/loan/{loanId}/repayments", loanAgreementUuid)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of(
                        "transactionReference", transactionReference,
                        "loanAgreementUuid", loanAgreementUuid,
                        "arrangementUuid", arrangementUuid,
                        "paidAmount", amount
                ))
                .retrieve()
                .toBodilessEntity();
    }
}
