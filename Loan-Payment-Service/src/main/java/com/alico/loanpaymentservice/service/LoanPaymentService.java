package com.alico.loanpaymentservice.service;

import com.alico.loanpaymentservice.dto.*;
import com.alico.loanpaymentservice.entity.LoanPaymentArrangement;
import com.alico.loanpaymentservice.entity.LoanPaymentTx;
import com.alico.loanpaymentservice.nosql.LoanPaymentAuditDoc;
import com.alico.loanpaymentservice.nosql.LoanPaymentAuditRepository;
import com.alico.loanpaymentservice.outbox.events.OutboxEvent;
import com.alico.loanpaymentservice.outbox.repo.OutboxEventRepository;
import com.alico.loanpaymentservice.repository.LoanPaymentArrangementRepository;
import com.alico.loanpaymentservice.repository.LoanPaymentTxRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.Objects;
import java.util.Optional;

@Service
public class LoanPaymentService {

    private final LoanPaymentArrangementRepository arrangementRepo;
    private final LoanPaymentTxRepository paymentTxRepo;
    private final LoanPaymentAuditRepository auditRepo; // optional for Mongo
    private final com.alico.loanpaymentservice.outbox.repo.OutboxEventRepository outboxRepo;      // for outbox pattern
    private final ObjectMapper objectMapper;             // for JSON payloads
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final int gracePeriodDays;
    private final String lateFeeType;
    private final BigDecimal lateFeeAmount;

    public LoanPaymentService(
            LoanPaymentArrangementRepository arrangementRepo,
            LoanPaymentTxRepository paymentTxRepo,
            KafkaTemplate<String, String> kafkaTemplate,
            @Nullable LoanPaymentAuditRepository auditRepo,
            OutboxEventRepository outboxRepo,
            ObjectMapper objectMapper
    ) {
        this(arrangementRepo, paymentTxRepo, kafkaTemplate, auditRepo, outboxRepo, objectMapper,
                5, "FLAT", new BigDecimal("25.00"));
    }

    @Autowired
    public LoanPaymentService(
            LoanPaymentArrangementRepository arrangementRepo,
            LoanPaymentTxRepository paymentTxRepo,
            KafkaTemplate<String, String> kafkaTemplate,
            @Nullable LoanPaymentAuditRepository auditRepo,
            OutboxEventRepository outboxRepo,
            ObjectMapper objectMapper,
            @Value("${lp.product.grace-period-days:5}") int gracePeriodDays,
            @Value("${lp.product.late-fee-type:FLAT}") String lateFeeType,
            @Value("${lp.product.late-fee-amount:25.00}") BigDecimal lateFeeAmount
    ) {
        this.arrangementRepo = arrangementRepo;
        this.paymentTxRepo = paymentTxRepo;
        this.outboxRepo = outboxRepo;
        this.objectMapper = objectMapper;
        this.kafkaTemplate = kafkaTemplate;
        this.auditRepo = auditRepo;
        this.gracePeriodDays = gracePeriodDays;
        this.lateFeeType = lateFeeType;
        this.lateFeeAmount = lateFeeAmount;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public LoanPaymentArrangement createArrangement(LoanPaymentArrangementCreateRequestDto dto) {
        // Check for duplicate if arrangementUUID is provided
        if (dto.getArrangementUUID() != null) {
            Optional<LoanPaymentArrangement> existing =
                    arrangementRepo.findByArrangementUUID(dto.getArrangementUUID());
            if (existing.isPresent()) {
                // if so http 409
                throw new IllegalStateException("Arrangement with same UUID already exists");
            }
        }

        LoanPaymentArrangement arrangement = new LoanPaymentArrangement();
        arrangement.setArrangementUUID(dto.getArrangementUUID());
        arrangement.setLoanAgreementUUID(dto.getLoanAgreementUUID());
        arrangement.setTotalAmount(dto.getTotalAmount());
        arrangement.setCurrency(normalizeCurrency(dto.getCurrency()));
        arrangement.setInstallmentSize(dto.getInstallmentSize());
        arrangement.setExpectedPaymentDate(dto.getExpectedPaymentDate());
        // paidAmount, remainingAmount, createdAt set by @PrePersist

        arrangementRepo.save(arrangement);
        //  Insert to Outbox as event for the "general-transactions-loanpayment" topic
        // e.g., "ARRANGEMENT_CREATED" with a JSON payload
        OutboxEvent event = new OutboxEvent();
        event.setAggregateType("PAYMENT_ARRANGEMENT");
        event.setAggregateId(arrangement.getArrangementUUID());
        event.setEventType("CREATED");

        // Build a JSON payload with arrangement data
        event.setPayloadJson(toJson(new ArrangementCreatedEventPayload(
                arrangement.getArrangementUUID(),
                arrangement.getLoanAgreementUUID(),
                arrangement.getTotalAmount()
        )));

        outboxRepo.save(event);
        // cancel publish to Kafka
        //  kafkaTemplate.send("general-transactions",
        //         "ArrangementCreated: " + arrangement.getArrangementUUID());

        // Optional: Save doc to Mongo
        //    saveAuditLog("ArrangementCreated", arrangement.getArrangementUUID(), "");

        return arrangement;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public LoanPaymentArrangement updateArrangement(String arrangementUUID,
                                                    LoanPaymentArrangementUpdateRequestDto dto) {
        LoanPaymentArrangement arrangement = arrangementRepo
                .findByArrangementUUID(arrangementUUID)
                .orElseThrow(() -> new IllegalArgumentException("Arrangement not found"));

        // concurrency check
        if (!arrangement.getArrangementVersion().equals(dto.getArrangementVersion())) {
            throw new IllegalStateException("Version mismatch (409) - concurrency conflict");
        }

        if (dto.getTotalAmount() != null) {
            arrangement.setTotalAmount(dto.getTotalAmount());
        }
        if (dto.getExpectedPaymentDate() != null) {
            arrangement.setExpectedPaymentDate(dto.getExpectedPaymentDate());
        }
        if (dto.getInstallmentSize() != null) {
            arrangement.setInstallmentSize(dto.getInstallmentSize());
        }
        arrangementRepo.save(arrangement);
        // Insert Outbox event
        OutboxEvent event = new OutboxEvent();
        event.setAggregateType("PAYMENT_ARRANGEMENT");
        event.setAggregateId(arrangement.getArrangementUUID());
        event.setEventType("UPDATED");

        event.setPayloadJson(toJson(new ArrangementUpdatedEventPayload(
                arrangement.getArrangementUUID(),
                arrangement.getLoanAgreementUUID(),
                arrangement.getArrangementVersion()
        )));

        outboxRepo.save(event);
        // Publish event
        // kafkaTemplate.send("general-transactions",
        //    "ArrangementUpdated: " + arrangementUUID);

        //  saveAuditLog("ArrangementUpdated", arrangementUUID, "");

        return arrangement;
    }

    @Transactional(readOnly = true)
    public LoanPaymentArrangement getArrangement(String arrangementUUID) {
        return arrangementRepo.findByArrangementUUID(arrangementUUID)
                .orElseThrow(() -> new IllegalArgumentException("Arrangement not found"));
    }

    /**
     * Submits a payment: calculates logic discount/penalty, updates arrangement's remaining/pid amounts,
     * logs a transaction, and fires an event to the Loan Service to update the agreement with the payment info.
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public SubmitPaymentResponseDto submitPayment(SubmitPaymentRequestDto dto) {
        if (dto.getArrangementUUID() == null || dto.getArrangementUUID().isBlank()) {
            throw new IllegalArgumentException("arrangementUUID must not be null or blank");
        }
        if (dto.getPayAmount() == null || dto.getPayAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("payAmount must be > 0");
        }
        String normalizedKey = normalizeIdempotencyKey(dto.getIdempotencyKey());
        String normalizedAccount = (dto.getAccountId() != null && !dto.getAccountId().isBlank())
                ? dto.getAccountId().trim()
                : "DEFAULT_ACCOUNT";
        String normalizedCurrency = normalizeCurrency(dto.getCurrency());
        String fingerprint = normalizedKey != null
                ? computeRequestFingerprint(
                        dto.getArrangementUUID(),
                        dto.getPayAmount(),
                        normalizedAccount,
                        normalizedCurrency,
                        dto.getPaymentDate())
                : null;

        if (normalizedKey != null) {
            Optional<LoanPaymentTx> existingTxOpt = paymentTxRepo.findByIdempotencyKey(normalizedKey);
            if (existingTxOpt.isPresent()) {
                LoanPaymentTx existingTx = existingTxOpt.get();
                if (!Objects.equals(existingTx.getRequestFingerprint(), fingerprint)) {
                    throw new PaymentIdempotencyConflictException(
                            "Idempotency-Key reused with mismatched payment parameters");
                }
                LoanPaymentArrangement existingArr = existingTx.getArrangement();
                return buildSubmitPaymentResponseDto(
                        existingTx,
                        existingArr,
                        existingTx.getFinalPaidAmount(),
                        existingTx.getDiscount(),
                        existingTx.getPenalty(),
                        existingTx.getPaymentDate());
            }
        }

        var arrangement = arrangementRepo.findByArrangementUUIDForUpdate(dto.getArrangementUUID())
                .or(() -> arrangementRepo.findByArrangementUUID(dto.getArrangementUUID()))
                .orElseThrow(() -> new IllegalArgumentException("Arrangement not found"));
        String arrangementCurrency = normalizeCurrency(arrangement.getCurrency());
        if (!arrangementCurrency.equals(normalizedCurrency)) {
            throw new IllegalArgumentException(
                    "Currency mismatch: payment=" + normalizedCurrency + ", arrangement=" + arrangementCurrency);
        }
        checkConcurrency(arrangement,(dto.getArrangementVersion()));

        LocalDateTime paymentDate = getPaymentDate(dto);
        BigDecimal discount = calculateDiscount(arrangement, paymentDate, dto.getPayAmount());
        BigDecimal penalty = calculatePenalty(arrangement, paymentDate, dto.getPayAmount());
        BigDecimal finalPaid = calculateFinalPaid(dto.getPayAmount(), discount, penalty);

        AllocationResult allocation = applyPaymentAllocation(arrangement, finalPaid);
        LoanPaymentTx tx = createPaymentTx(
                arrangement,
                dto,
                discount,
                penalty,
                finalPaid,
                allocation,
                paymentDate,
                normalizedKey,
                fingerprint,
                normalizedAccount,
                normalizedCurrency);

        insertOutboxEvents(arrangement, tx);

        return buildSubmitPaymentResponseDto(tx, arrangement, finalPaid, discount, penalty, paymentDate);
    }


    private void checkConcurrency(LoanPaymentArrangement arrangement, Long arrangementVersion) {
        if (arrangementVersion != null && !arrangement.getArrangementVersion().equals(arrangementVersion)) {
            throw new IllegalStateException("Version mismatch (409) - concurrency conflict");
        }
    }

    private LocalDateTime getPaymentDate(SubmitPaymentRequestDto dto) {
        return (dto.getPaymentDate() != null) ? dto.getPaymentDate() : LocalDateTime.now();
    }

    private BigDecimal calculateDiscount(LoanPaymentArrangement arrangement, LocalDateTime paymentDate, BigDecimal payAmount) {
        if (paymentDate.isBefore(arrangement.getExpectedPaymentDate().minusDays(30))) {
            return payAmount.multiply(BigDecimal.valueOf(0.001));
        }
        return BigDecimal.ZERO;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ReversePaymentResponseDto reversePayment(ReversePaymentRequestDto dto) {
        String key = normalizeIdempotencyKey(dto != null ? dto.getOriginalIdempotencyKey() : null);
        if (key == null) {
            throw new IllegalArgumentException("originalIdempotencyKey must not be null or blank");
        }
        LoanPaymentTx tx = paymentTxRepo.findByIdempotencyKey(key)
                .orElseThrow(() -> new IllegalArgumentException("Payment transaction not found: " + key));
        LoanPaymentArrangement arrangement = arrangementRepo
                .findByArrangementUUIDForUpdate(tx.getArrangement().getArrangementUUID())
                .or(() -> arrangementRepo.findByArrangementUUID(tx.getArrangement().getArrangementUUID()))
                .orElseThrow(() -> new IllegalArgumentException("Arrangement not found"));

        BigDecimal applied = tx.getAppliedAmount() != null ? tx.getAppliedAmount() : tx.getFinalPaidAmount();
        if (tx.isReversed()) {
            return ReversePaymentResponseDto.builder()
                    .originalIdempotencyKey(key)
                    .reversalReference(tx.getReversalReference())
                    .arrangementUUID(arrangement.getArrangementUUID())
                    .reversedAmount(applied.setScale(2, RoundingMode.HALF_UP))
                    .updatedRemainingAmount(arrangement.getRemainingAmount().setScale(2, RoundingMode.HALF_UP))
                    .replayed(true)
                    .build();
        }

        BigDecimal suspense = tx.getSuspenseAmount() != null ? tx.getSuspenseAmount() : BigDecimal.ZERO;
        BigDecimal restoredPaid = (arrangement.getPaidAmount() != null ? arrangement.getPaidAmount() : BigDecimal.ZERO)
                .subtract(applied).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
        BigDecimal restoredRemaining = (arrangement.getRemainingAmount() != null ? arrangement.getRemainingAmount() : BigDecimal.ZERO)
                .add(applied).setScale(2, RoundingMode.HALF_UP);
        BigDecimal restoredSuspense = (arrangement.getUnappliedSuspense() != null ? arrangement.getUnappliedSuspense() : BigDecimal.ZERO)
                .subtract(suspense).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);

        arrangement.setPaidAmount(restoredPaid);
        arrangement.setRemainingAmount(restoredRemaining);
        arrangement.setUnappliedSuspense(restoredSuspense);
        arrangementRepo.save(arrangement);

        String reversalRef = key + "-REV";
        tx.setReversed(true);
        tx.setReversalReference(reversalRef);
        paymentTxRepo.save(tx);

        OutboxEvent reversalEvent = new OutboxEvent();
        reversalEvent.setAggregateType("PAYMENT_TX");
        reversalEvent.setAggregateId(tx.getId().toString());
        reversalEvent.setEventType("PAYMENT_REVERSED");
        reversalEvent.setPayloadJson(toJson(new PaymentReversedEventPayload(
                arrangement.getArrangementUUID(),
                key,
                reversalRef,
                applied.setScale(2, RoundingMode.HALF_UP),
                dto.getReason() != null ? dto.getReason() : "reversal")));
        outboxRepo.save(reversalEvent);

        return ReversePaymentResponseDto.builder()
                .originalIdempotencyKey(key)
                .reversalReference(reversalRef)
                .arrangementUUID(arrangement.getArrangementUUID())
                .reversedAmount(applied.setScale(2, RoundingMode.HALF_UP))
                .updatedRemainingAmount(restoredRemaining)
                .replayed(false)
                .build();
    }

    private BigDecimal calculatePenalty(LoanPaymentArrangement arrangement, LocalDateTime paymentDate, BigDecimal payAmount) {
        if (arrangement.getExpectedPaymentDate() == null || !paymentDate.isAfter(arrangement.getExpectedPaymentDate())) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        long daysLate = ChronoUnit.DAYS.between(
                arrangement.getExpectedPaymentDate().toLocalDate(),
                paymentDate.toLocalDate());
        if (daysLate <= gracePeriodDays) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        if ("PERCENT".equalsIgnoreCase(lateFeeType)) {
            return payAmount.multiply(lateFeeAmount)
                    .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        }
        return lateFeeAmount.setScale(2, RoundingMode.HALF_UP);
    }

    private String normalizeCurrency(String raw) {
        if (raw == null || raw.isBlank()) {
            return "USD";
        }
        String ccy = raw.trim().toUpperCase();
        if (ccy.length() != 3 || !ccy.chars().allMatch(Character::isLetter)) {
            throw new IllegalArgumentException("Currency must be a 3-letter ISO code");
        }
        return ccy;
    }

    private BigDecimal calculateFinalPaid(BigDecimal payAmount, BigDecimal discount, BigDecimal penalty) {
        return payAmount.subtract(discount).add(penalty).setScale(2, RoundingMode.HALF_UP);
    }

    private AllocationResult applyPaymentAllocation(LoanPaymentArrangement arrangement, BigDecimal finalPaid) {
        BigDecimal existingPaid = arrangement.getPaidAmount() != null ? arrangement.getPaidAmount() : BigDecimal.ZERO;
        BigDecimal currentRemaining = arrangement.getRemainingAmount() != null
                ? arrangement.getRemainingAmount()
                : arrangement.getTotalAmount().subtract(existingPaid);
        BigDecimal allocatableRemaining = currentRemaining.max(BigDecimal.ZERO);

        BigDecimal appliedToBalance = finalPaid.min(allocatableRemaining).setScale(2, RoundingMode.HALF_UP);
        BigDecimal excessToSuspense = finalPaid.subtract(appliedToBalance).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);

        arrangement.setPaidAmount(existingPaid.add(appliedToBalance).setScale(2, RoundingMode.HALF_UP));
        arrangement.setRemainingAmount(allocatableRemaining.subtract(appliedToBalance).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP));
        BigDecimal existingSuspense = arrangement.getUnappliedSuspense() != null
                ? arrangement.getUnappliedSuspense().max(BigDecimal.ZERO)
                : BigDecimal.ZERO;
        arrangement.setUnappliedSuspense(existingSuspense.add(excessToSuspense).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP));
        arrangementRepo.save(arrangement);
        return new AllocationResult(appliedToBalance, excessToSuspense);
    }

    private LoanPaymentTx createPaymentTx(
            LoanPaymentArrangement arrangement,
            SubmitPaymentRequestDto dto,
            BigDecimal discount,
            BigDecimal penalty,
            BigDecimal finalPaid,
            AllocationResult allocation,
            LocalDateTime paymentDate,
            String idempotencyKey,
            String requestFingerprint,
            String accountId,
            String currency) {
        LoanPaymentTx tx = new LoanPaymentTx();
        tx.setArrangement(arrangement);
        tx.setPayAmount(dto.getPayAmount().setScale(2, RoundingMode.HALF_UP));
        tx.setDiscount(discount.setScale(2, RoundingMode.HALF_UP));
        tx.setPenalty(penalty.setScale(2, RoundingMode.HALF_UP));
        tx.setFinalPaidAmount(finalPaid);
        tx.setAppliedAmount(allocation.appliedAmount());
        tx.setSuspenseAmount(allocation.suspenseAmount());
        tx.setIdempotencyKey(idempotencyKey);
        tx.setRequestFingerprint(requestFingerprint);
        tx.setAccountId(accountId);
        tx.setCurrency(currency);
        tx.setPaymentDate(paymentDate);
        return paymentTxRepo.save(tx);
    }

    private void insertOutboxEvents(LoanPaymentArrangement arrangement, LoanPaymentTx tx) {
        OutboxEvent generalEvent = new OutboxEvent();
        generalEvent.setAggregateType("PAYMENT_TX");
        generalEvent.setAggregateId(tx.getId().toString());
        generalEvent.setEventType("PAYMENT_SUBMITTED");
        generalEvent.setPayloadJson(toJson(new PaymentSubmittedEventPayload(
                arrangement.getArrangementUUID(),
                tx.getId(),
                tx.getFinalPaidAmount())));
        outboxRepo.save(generalEvent);

        BigDecimal loanReductionAmount = tx.getAppliedAmount() != null ? tx.getAppliedAmount() : tx.getFinalPaidAmount();
        if (loanReductionAmount != null && loanReductionAmount.compareTo(BigDecimal.ZERO) > 0) {
            OutboxEvent loanUpdateEvent = new OutboxEvent();
            loanUpdateEvent.setAggregateType("LOAN_UPDATE");
            loanUpdateEvent.setAggregateId(arrangement.getLoanAgreementUUID());
            loanUpdateEvent.setEventType("PAYMENT_POSTED");
            loanUpdateEvent.setPayloadJson(toJson(new LoanUpdateEventPayload(
                    arrangement.getLoanAgreementUUID(),
                    tx.getId(),
                    arrangement.getArrangementUUID(),
                    loanReductionAmount)));
            outboxRepo.save(loanUpdateEvent);
        }
    }

    private SubmitPaymentResponseDto buildSubmitPaymentResponseDto(LoanPaymentTx tx, LoanPaymentArrangement arrangement, BigDecimal finalPaid, BigDecimal discount, BigDecimal penalty, LocalDateTime paymentDate) {
        BigDecimal totalSuspense = arrangement.getUnappliedSuspense() != null
                ? arrangement.getUnappliedSuspense().setScale(2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal txApplied = tx.getAppliedAmount() != null ? tx.getAppliedAmount() : finalPaid;
        return SubmitPaymentResponseDto.builder()
                .transactionId(tx.getId().toString())
                .arrangementUUID(arrangement.getArrangementUUID())
                .finalPaidAmount(finalPaid)
                .appliedAmount(txApplied)
                .unappliedSuspenseAmount(totalSuspense)
                .discount(discount)
                .penalty(penalty)
                .paymentDate(paymentDate)
                .updatedRemainingAmount(arrangement.getRemainingAmount().max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP))
                .updatedArrangementVersion(arrangement.getArrangementVersion())
                .build();
    }

    private String normalizeIdempotencyKey(String key) {
        return (key == null || key.isBlank()) ? null : key.trim();
    }

    private String computeRequestFingerprint(
            String arrangementUUID,
            BigDecimal payAmount,
            String accountId,
            String currency,
            LocalDateTime paymentDate) {
        String normalizedAmount = payAmount != null
                ? payAmount.setScale(2, RoundingMode.HALF_UP).toPlainString()
                : "0.00";
        String normalizedDate = paymentDate != null
                ? paymentDate.truncatedTo(ChronoUnit.SECONDS).toString()
                : "";
        String canonical = String.join("|",
                String.valueOf(arrangementUUID),
                normalizedAmount,
                accountId,
                currency,
                normalizedDate);
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private record AllocationResult(BigDecimal appliedAmount, BigDecimal suspenseAmount) {}

    private void saveAuditLog(String event, String arrangementUUID, String payload) {
        if (auditRepo == null) return; // if Mongo not used
        LoanPaymentAuditDoc doc = new LoanPaymentAuditDoc();
        doc.setArrangementUUID(arrangementUUID);
        doc.setEvent(event);
        doc.setPayloadJson(payload);
        doc.setTimestamp(LocalDateTime.now());
        auditRepo.save(doc);
    }

    // Helper to convert an object => JSON
    private String toJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            throw new RuntimeException("JSON conversion error", e);
        }
    }
    //  Why Records are used for Outbox Events:
    //  1.  Clarity: Each record name corresponds to a distinct event type.
    //	2.	Type-Safety: Open / Close principle If you add or remove fields, the record strongly enforces that structure.
    //	3.	Immutability: Encourages safer multi-threaded or concurrent usage, especially in event-driven contexts.
    //	4.	Less Boilerplate: No need for getters, equals(), or constructors with many arguments.
    static record ArrangementCreatedEventPayload(String arrangementUUID,
                                                 String loanAgreementUUID,
                                                 java.math.BigDecimal totalAmount) {}

    static record ArrangementUpdatedEventPayload(String arrangementUUID,
                                                 String loanAgreementUUID,
                                                 Long arrangementVersion) {}

    static record PaymentSubmittedEventPayload(String arrangementUUID,
                                               Long txId,
                                               java.math.BigDecimal finalPaidAmount) {}

    static record LoanUpdateEventPayload(String loanAgreementUUID,
                                         Long txId,
                                         String arrangementUUID,
                                         java.math.BigDecimal paidAmount) {}

    static record PaymentReversedEventPayload(String arrangementUUID,
                                              String originalIdempotencyKey,
                                              String reversalReference,
                                              java.math.BigDecimal reversedAmount,
                                              String reason) {}

}