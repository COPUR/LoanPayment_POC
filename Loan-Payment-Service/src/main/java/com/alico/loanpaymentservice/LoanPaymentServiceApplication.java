package com.alico.loanpaymentservice;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class LoanPaymentServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(LoanPaymentServiceApplication.class, args);
    }
}