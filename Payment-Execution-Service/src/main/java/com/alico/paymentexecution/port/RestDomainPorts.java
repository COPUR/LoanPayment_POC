package com.alico.paymentexecution.port;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.util.Map;

@Component
public class RestDomainPorts implements CurrentAccountPort, ConsumerLoanPort {

    private final RestClient currentAccountClient;
    private final RestClient loanServiceClient;

    public RestDomainPorts(
            @Value("${lp.services.current-account-url:http://current-account-service:8084}") String currentAccountUrl,
            @Value("${lp.services.loan-service-url:http://loan-service:8082}") String loanServiceUrl) {
        this.currentAccountClient = RestClient.builder().baseUrl(currentAccountUrl).build();
        this.loanServiceClient = RestClient.builder().baseUrl(loanServiceUrl).build();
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
