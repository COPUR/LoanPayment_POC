package com.alico.paymentexecution.service;

import com.alico.paymentexecution.domain.CompensationAuditEntry;
import com.alico.paymentexecution.domain.OutboxEvent;
import com.alico.paymentexecution.domain.PaymentControlRecord;
import com.alico.paymentexecution.domain.PaymentControlStatus;
import com.alico.paymentexecution.dto.PaymentExecutionDtos.*;
import com.alico.paymentexecution.repository.CompensationAuditRepository;
import com.alico.paymentexecution.repository.OutboxEventRepository;
import com.alico.paymentexecution.repository.PaymentControlRecordRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class PaymentControlRecordService {

    private final PaymentControlRecordRepository controlRepo;
    private final OutboxEventRepository outboxRepo;
    private final CompensationAuditRepository compensationAuditRepo;
    private final ObjectMapper objectMapper;

    public PaymentControlRecordService(
            PaymentControlRecordRepository controlRepo,
            OutboxEventRepository outboxRepo,
            CompensationAuditRepository compensationAuditRepo,
            ObjectMapper objectMapper) {
        this.controlRepo = controlRepo;
        this.outboxRepo = outboxRepo;
        this.compensationAuditRepo = compensationAuditRepo;
        this.objectMapper = objectMapper;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED)
    public PaymentControlRecordResponse initiate(RepaymentExecutionRequest req) {
        BigDecimal normalizedAmount = validateMoney(req.amount());
        String currency = validateCurrency(req.currency());
        String ref = req.transactionReference().trim();
        String fingerprint = fingerprint(req.loanAgreementUuid(), req.arrangementUuid(), req.accountId(), normalizedAmount, currency);

        Optional<PaymentControlRecord> existingOpt = controlRepo.findByTransactionReference(ref);
        if (existingOpt.isPresent()) {
            PaymentControlRecord existing = existingOpt.get();
            if (!existing.getRequestFingerprint().equals(fingerprint)) {
                throw new IllegalStateException("Idempotency conflict for transactionReference " + ref);
            }
            return toResponse(existing);
        }

        PaymentControlRecord record = new PaymentControlRecord();
        record.setTransactionReference(ref);
        record.setLoanAgreementUuid(req.loanAgreementUuid().trim());
        record.setArrangementUuid(req.arrangementUuid().trim());
        record.setAccountId(req.accountId().trim());
        record.setAmount(normalizedAmount);
        record.setCurrency(currency);
        record.setRequestFingerprint(fingerprint);
        record.setStatus(PaymentControlStatus.INITIATED);
        PaymentControlRecord saved = controlRepo.save(record);

        saveOutbox(saved, "PaymentInitiated");
        return toResponse(saved);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED)
    public PaymentControlRecordResponse markDebited(String transactionReference) {
        return transition(transactionReference, PaymentControlStatus.DEBITED, null, "PaymentDebited");
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED)
    public PaymentControlRecordResponse markBooked(String transactionReference) {
        return transition(transactionReference, PaymentControlStatus.BOOKED, null, "PaymentBooked");
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED)
    public PaymentControlRecordResponse markSettled(String transactionReference) {
        return transition(transactionReference, PaymentControlStatus.SETTLED, null, "PaymentSettled");
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED)
    public PaymentControlRecordResponse markRejected(String transactionReference, String reason) {
        return transition(transactionReference, PaymentControlStatus.REJECTED, reason, "PaymentRejected");
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED)
    public PaymentControlRecordResponse markReversed(String transactionReference, String reason) {
        PaymentControlRecord record = controlRepo.findByTransactionReference(transactionReference)
                .orElseThrow(() -> new NoSuchElementException("Payment control record not found: " + transactionReference));
        record.setStatus(PaymentControlStatus.REVERSED);
        String effectiveReason = (reason == null || reason.isBlank()) ? "Saga compensation reversal" : reason;
        record.setFailureReason(effectiveReason);
        PaymentControlRecord saved = controlRepo.saveAndFlush(record);
        saveOutbox(saved, "PaymentReversed");
        recordCompensationAudit(saved, effectiveReason);
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public CompensationAuditResponse getCompensationAudit(String transactionReference) {
        CompensationAuditEntry entry = compensationAuditRepo.findByTransactionReference(transactionReference)
                .orElseThrow(() -> new NoSuchElementException("Compensation audit not found: " + transactionReference));
        return new CompensationAuditResponse(
                entry.getTransactionReference(),
                entry.getReversalReference(),
                entry.getAccountId(),
                entry.getLoanAgreementUuid(),
                entry.getAmount(),
                entry.getCurrency(),
                entry.getReason(),
                entry.getStatus(),
                entry.getRecordedAt());
    }

    @Transactional(readOnly = true)
    public PaymentControlRecordResponse getByTransactionReference(String transactionReference) {
        PaymentControlRecord record = controlRepo.findByTransactionReference(transactionReference)
                .orElseThrow(() -> new NoSuchElementException("Payment control record not found: " + transactionReference));
        return toResponse(record);
    }

    private PaymentControlRecordResponse transition(String ref, PaymentControlStatus target, String reason, String eventType) {
        PaymentControlRecord record = controlRepo.findByTransactionReference(ref)
                .orElseThrow(() -> new NoSuchElementException("Payment control record not found: " + ref));
        record.setStatus(target);
        if (reason != null) {
            record.setFailureReason(reason);
        }
        PaymentControlRecord saved = controlRepo.saveAndFlush(record);
        saveOutbox(saved, eventType);
        return toResponse(saved);
    }

    private void saveOutbox(PaymentControlRecord record, String eventType) {
        String eventId = UUID.randomUUID().toString();
        LocalDateTime now = LocalDateTime.now();
        OutboxEvent event = new OutboxEvent();
        event.setEventId(eventId);
        event.setTransactionReference(record.getTransactionReference());
        event.setSchemaVersion("1.0");
        event.setAggregateType("PAYMENT_CONTROL_RECORD");
        event.setAggregateId(record.getTransactionReference());
        event.setEventType(eventType);
        event.setOccurredAt(now);
        event.setPublished(false);
        event.setPayloadJson(toJson(Map.of(
                "eventId", eventId,
                "schemaVersion", "1.0",
                "transactionReference", record.getTransactionReference(),
                "status", record.getStatus().name(),
                "loanAgreementUuid", record.getLoanAgreementUuid(),
                "accountId", record.getAccountId(),
                "amount", record.getAmount(),
                "currency", record.getCurrency(),
                "occurredAt", now.toString()
        )));
        outboxRepo.save(event);
    }

    private void recordCompensationAudit(PaymentControlRecord record, String reason) {
        if (compensationAuditRepo.findByTransactionReference(record.getTransactionReference()).isPresent()) {
            return;
        }
        CompensationAuditEntry audit = new CompensationAuditEntry();
        audit.setTransactionReference(record.getTransactionReference());
        audit.setReversalReference(record.getTransactionReference() + "-REV");
        audit.setAccountId(record.getAccountId());
        audit.setLoanAgreementUuid(record.getLoanAgreementUuid());
        audit.setAmount(record.getAmount());
        audit.setCurrency(record.getCurrency());
        audit.setReason(reason);
        audit.setStatus("COMPENSATED");
        compensationAuditRepo.save(audit);
    }

    private static BigDecimal validateMoney(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0 || amount.scale() > 2) {
            throw new IllegalArgumentException("Amount must be > 0 with scale <= 2");
        }
        return amount.setScale(2, RoundingMode.UNNECESSARY);
    }

    private static String validateCurrency(String currency) {
        if (currency == null || currency.trim().length() != 3) {
            throw new IllegalArgumentException("Currency must be a 3-letter ISO code");
        }
        return currency.trim().toUpperCase(Locale.ROOT);
    }

    private static String fingerprint(String loanId, String arrId, String accountId, BigDecimal amount, String currency) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            String raw = loanId.trim() + "|" + arrId.trim() + "|" + accountId.trim()
                    + "|" + amount.toPlainString() + "|" + currency;
            return HexFormat.of().formatHex(md.digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private String toJson(Object payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize outbox payload", e);
        }
    }

    private static PaymentControlRecordResponse toResponse(PaymentControlRecord r) {
        return new PaymentControlRecordResponse(
                r.getTransactionReference(), r.getLoanAgreementUuid(), r.getArrangementUuid(),
                r.getAccountId(), r.getAmount(), r.getCurrency(),
                r.getStatus(), r.getFailureReason(), r.getVersion());
    }
}
