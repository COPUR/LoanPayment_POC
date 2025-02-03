package com.alico.loanpaymentservice.service;

import com.alico.loanpaymentservice.dto.*;
import com.alico.loanpaymentservice.entity.LoanPaymentArrangement;
import com.alico.loanpaymentservice.entity.LoanPaymentTx;
import com.alico.loanpaymentservice.nosql.LoanPaymentAuditDoc;
import com.alico.loanpaymentservice.nosql.LoanPaymentAuditRepository;
import com.alico.loanpaymentservice.outbox.repo.OutboxEventRepository;
import com.alico.loanpaymentservice.repository.LoanPaymentArrangementRepository;
import com.alico.loanpaymentservice.entity.LoanPaymentTxRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.transaction.Transactional;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.Optional;

@Service
public class LoanPaymentService {

    private final LoanPaymentArrangementRepository arrangementRepo;
    private final LoanPaymentTxRepository paymentTxRepo;
    private final LoanPaymentAuditRepository auditRepo; // optional for Mongo
    private final com.alico.loanpaymentservice.outbox.repo.OutboxEventRepository outboxRepo;      // for outbox pattern
    private final ObjectMapper objectMapper;             // for JSON payloads
    private final KafkaTemplate<String, String> kafkaTemplate;

    public LoanPaymentService(
            LoanPaymentArrangementRepository arrangementRepo,
            LoanPaymentTxRepository paymentTxRepo,
            KafkaTemplate<String, String> kafkaTemplate,
            LoanPaymentAuditRepository auditRepo,
            OutboxEventRepository outboxRepo,
            ObjectMapper objectMapper
    ) {
        this.arrangementRepo = arrangementRepo;
        this.paymentTxRepo = paymentTxRepo;
        this.outboxRepo = outboxRepo;
        this.objectMapper = objectMapper;
        this.kafkaTemplate = kafkaTemplate;
        this.auditRepo = auditRepo;
    }

    @Transactional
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

    @Transactional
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

    @Transactional
    public LoanPaymentArrangement getArrangement(String arrangementUUID) {
        return arrangementRepo.findByArrangementUUID(arrangementUUID)
                .orElseThrow(() -> new IllegalArgumentException("Arrangement not found"));
    }

    /**
     * Submits a payment: calculates logic discount/penalty, updates arrangement's remaining/pid amounts,
     * logs a transaction, and fires an event to the Loan Service to update the agreement with the payment info.
     */
    @Transactional
    public SubmitPaymentResponseDto submitPayment(SubmitPaymentRequestDto dto) {
        var arrangement = getArrangement(dto.getArrangementUUID());
        checkConcurrency(arrangement, dto.getArrangementVersion());

        LocalDateTime paymentDate = getPaymentDate(dto);
        BigDecimal discount = calculateDiscount(arrangement, paymentDate, dto.getPayAmount());
        BigDecimal penalty = calculatePenalty(arrangement, paymentDate, dto.getPayAmount());
        BigDecimal finalPaid = calculateFinalPaid(dto.getPayAmount(), discount, penalty);

        updateArrangement(arrangement, finalPaid);
        LoanPaymentTx tx = createPaymentTx(arrangement, dto, discount, penalty, finalPaid, paymentDate);

        insertOutboxEvents(arrangement, tx);

        return buildSubmitPaymentResponseDto(tx, arrangement, finalPaid, discount, penalty, paymentDate);
    }

    private LoanPaymentArrangement getArrangement(String arrangementUUID) {
        return arrangementRepo.findByArrangementUUID(arrangementUUID)
                .orElseThrow(() -> new IllegalArgumentException("Arrangement not found"));
    }

    private void checkConcurrency(LoanPaymentArrangement arrangement, Integer arrangementVersion) {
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

    private BigDecimal calculatePenalty(LoanPaymentArrangement arrangement, LocalDateTime paymentDate, BigDecimal payAmount) {
        if (paymentDate.isAfter(arrangement.getExpectedPaymentDate())) {
            long daysLate = java.time.temporal.ChronoUnit.DAYS.between(arrangement.getExpectedPaymentDate(), paymentDate);
            if (daysLate < 30) {
                daysLate = 30;
            }
            BigDecimal monthsLate = BigDecimal.valueOf(daysLate / 30.0);
            return payAmount.multiply(BigDecimal.valueOf(0.001)).multiply(monthsLate);
        }
        return BigDecimal.ZERO;
    }

    private BigDecimal calculateFinalPaid(BigDecimal payAmount, BigDecimal discount, BigDecimal penalty) {
        return payAmount.subtract(discount).add(penalty).setScale(2, RoundingMode.HALF_UP);
    }

    private void updateArrangement(LoanPaymentArrangement arrangement, BigDecimal finalPaid) {
        arrangement.setPaidAmount(arrangement.getPaidAmount().add(finalPaid));
        arrangement.setRemainingAmount(arrangement.getTotalAmount().subtract(arrangement.getPaidAmount()));
        arrangementRepo.save(arrangement);
    }

    private LoanPaymentTx createPaymentTx(LoanPaymentArrangement arrangement, SubmitPaymentRequestDto dto, BigDecimal discount, BigDecimal penalty, BigDecimal finalPaid, LocalDateTime paymentDate) {
        LoanPaymentTx tx = new LoanPaymentTx();
        tx.setArrangement(arrangement);
        tx.setPayAmount(dto.getPayAmount().setScale(2, RoundingMode.HALF_UP));
        tx.setDiscount(discount.setScale(2, RoundingMode.HALF_UP));
        tx.setPenalty(penalty.setScale(2, RoundingMode.HALF_UP));
        tx.setFinalPaidAmount(finalPaid);
        tx.setPaymentDate(paymentDate);
        return paymentTxRepo.save(tx);
    }

    private void insertOutboxEvents(LoanPaymentArrangement arrangement, LoanPaymentTx tx) {
        OutboxEvent generalEvent = new OutboxEvent();
        generalEvent.setAggregateType("PAYMENT_TX");
        generalEvent.setAggregateId(tx.getId().toString());
        generalEvent.setEventType("PAYMENT_SUBMITTED");
        generalEvent.setPayloadJson(toJson(new PaymentSubmittedEventPayload(arrangement.getArrangementUUID(), tx.getId(), null)));
        outboxRepo.save(generalEvent);

        OutboxEvent loanUpdateEvent = new OutboxEvent();
        loanUpdateEvent.setAggregateType("LOAN_UPDATE");
        loanUpdateEvent.setAggregateId(arrangement.getLoanAgreementUUID());
        loanUpdateEvent.setEventType("PAYMENT_POSTED");
        loanUpdateEvent.setPayloadJson(toJson(new LoanUpdateEventPayload(arrangement.getLoanAgreementUUID(), tx.getId(), arrangement.getArrangementUUID())));
        outboxRepo.save(loanUpdateEvent);
    }

    private SubmitPaymentResponseDto buildSubmitPaymentResponseDto(LoanPaymentTx tx, LoanPaymentArrangement arrangement, BigDecimal finalPaid, BigDecimal discount, BigDecimal penalty, LocalDateTime paymentDate) {
        return SubmitPaymentResponseDto.builder()
                .transactionId(tx.getId().toString())
                .arrangementUUID(arrangement.getArrangementUUID())
                .finalPaidAmount(finalPaid)
                .discount(discount)
                .penalty(penalty)
                .paymentDate(paymentDate)
                .updatedRemainingAmount(arrangement.getRemainingAmount().setScale(2, RoundingMode.HALF_UP))
                .updatedArrangementVersion(arrangement.getArrangementVersion())
                .build();
    }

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
                                         String arrangementUUID) {}

}