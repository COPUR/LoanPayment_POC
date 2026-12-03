package com.loan.infrastructure.config;

import com.loan.domain.service.LoanDomainService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class BeanConfig {

    @Bean
    public LoanDomainService loanDomainService() {
        return new LoanDomainService();
    }
}
