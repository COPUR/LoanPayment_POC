package com.alico.loanpaymentservice.nosql;

import lombok.Getter;
import lombok.Setter;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.annotation.Id;

import java.time.LocalDateTime;

@Document(collection = "loan_payment_audit")
@Getter
@Setter
public class LoanPaymentAuditDoc {

    @Id
    private String id;
    private String arrangementUUID;
    private String event;
    private LocalDateTime timestamp;
    private String payloadJson;
}