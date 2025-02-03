package com.alico.loanpaymentservice.nosql;

import org.springframework.data.mongodb.repository.MongoRepository;

public interface LoanPaymentAuditRepository extends MongoRepository<LoanPaymentAuditDoc, String> {
}