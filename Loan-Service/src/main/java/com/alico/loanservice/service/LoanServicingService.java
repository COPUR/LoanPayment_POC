package com.alico.loanservice.service;

import com.alico.loanservice.dto.LoanServicingDtos.*;
import com.alico.loanservice.entity.*;
import com.alico.loanservice.outbox.events.OutboxLoanEvent;
import com.alico.loanservice.outbox.repo.OutboxEventRepository;
import com.alico.loanservice.repository.*;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Consumer Loan P0 servicing operations (UC1, UC6, UC9, UC10, UC16, UC18, UC19 + idempotency/concurrency/currency).
 * Single-domain READ_COMMITTED transactions with PESSIMISTIC_WRITE locks and atomic transactional outbox writes.
 */
@Service
public class LoanServicingService {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    private static final BigDecimal DAYS_IN_YEAR = BigDecimal.valueOf(36500);

    private final LoanAgreementRepository agreementRepo;
    private final LoanExecutionRepository executionRepo;
    private final LoanInstallmentRepository installmentRepo;
    private final LoanPaymentAllocationRepository allocationRepo;
    private final LoanAccrualEntryRepository accrualRepo;
    private final LoanEodRunRepository eodRunRepo;
    private final OutboxEventRepository outboxRepo;
    private final ObjectMapper objectMapper;
    private final int gracePeriodDays;
    private final String lateFeeType;
    private final BigDecimal lateFeeAmount;

    public LoanServicingService(
            LoanAgreementRepository agreementRepo,
            LoanExecutionRepository executionRepo,
            LoanInstallmentRepository installmentRepo,
            LoanPaymentAllocationRepository allocationRepo,
            LoanAccrualEntryRepository accrualRepo,
            LoanEodRunRepository eodRunRepo,
            OutboxEventRepository outboxRepo,
            ObjectMapper objectMapper,
            @Value("${lp.product.grace-period-days:5}") int gracePeriodDays,
            @Value("${lp.product.late-fee-type:FLAT}") String lateFeeType,
            @Value("${lp.product.late-fee-amount:25.00}") BigDecimal lateFeeAmount) {
        this.agreementRepo = agreementRepo;
        this.executionRepo = executionRepo;
        this.installmentRepo = installmentRepo;
        this.allocationRepo = allocationRepo;
        this.accrualRepo = accrualRepo;
        this.eodRunRepo = eodRunRepo;
        this.outboxRepo = outboxRepo;
        this.objectMapper = objectMapper;
        this.gracePeriodDays = gracePeriodDays;
        this.lateFeeType = lateFeeType;
        this.lateFeeAmount = lateFeeAmount;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public DisbursementResponse disburseSingleTranche(String loanId, DisbursementRequest req) {
        LoanAgreement loan = agreementRepo.findByAgreementUUIDForUpdate(loanId)
                .orElseThrow(() -> new IllegalArgumentException("Loan not found: " + loanId));
        List<LoanInstallment> existingSchedule = installmentRepo.findByAgreementUUIDOrderByInstallmentNumberAsc(loanId);
        if (!existingSchedule.isEmpty()) {
            return new DisbursementResponse(
                    loan.getAgreementUUID(),
                    loan.getEnumLoanAgreementStatus().name(),
                    loan.getDisbursedAmount().setScale(2, RoundingMode.HALF_UP),
                    loan.getLoanAmount().setScale(2, RoundingMode.HALF_UP),
                    loanCurrency(loan),
                    existingSchedule.size(),
                    "LoanDisbursed",
                    true);
        }
        if (loan.getEnumLoanAgreementStatus() == LoanAgreementStatus.CLOSED
                || loan.getEnumLoanAgreementStatus() == LoanAgreementStatus.WRITTEN_OFF) {
            throw new IllegalStateException("Cannot disburse terminal loan: " + loanId);
        }

        BigDecimal principal = loan.getLoanAmount().setScale(2, RoundingMode.HALF_UP);
        int count = loan.getInstallments() != null && loan.getInstallments() > 0 ? loan.getInstallments() : 12;
        LocalDate disbursementDate = req.disbursementDate() != null ? req.disbursementDate() : LocalDate.now();
        LocalDate firstDueDate = req.firstDueDate() != null ? req.firstDueDate() : disbursementDate.plusMonths(1);

        loan.setEnumLoanAgreementStatus(LoanAgreementStatus.ACTIVE);
        loan.setDisbursedAmount(principal);
        loan.setLoanAmount(principal);
        loan.setDelinquencyStatus(DelinquencyStatus.CURRENT);
        loan.setDaysPastDue(0);
        agreementRepo.save(loan);

        LoanExecution execution = executionRepo.findByAgreementUUID(loanId)
                .orElseGet(() -> {
                    LoanExecution created = new LoanExecution(loanId, LoanAgreementStatus.ACTIVE);
                    created.setExecutionUUID(UUID.randomUUID().toString());
                    return created;
                });
        execution.setEnumLoanExecutionStatus(LoanAgreementStatus.ACTIVE);
        execution.setDisbursementDate(disbursementDate);
        executionRepo.save(execution);

        List<LoanInstallment> schedule = buildAmortizationSchedule(loanId, principal, loan.getInterestRate(), count, firstDueDate);
        installmentRepo.saveAll(schedule);

        writeOutbox("LOAN_AGREEMENT", loanId, "LoanDisbursed", Map.of(
                "transactionReference", req.transactionReference() != null ? req.transactionReference() : "DISB-" + loanId,
                "agreementUUID", loanId,
                "settlementAccountId", req.settlementAccountId() != null ? req.settlementAccountId() : "",
                "disbursedAmount", principal,
                "currency", loanCurrency(loan),
                "installmentCount", schedule.size()
        ));

        return new DisbursementResponse(
                loanId,
                LoanAgreementStatus.ACTIVE.name(),
                principal,
                principal,
                loanCurrency(loan),
                schedule.size(),
                "LoanDisbursed",
                false);
    }

    @Transactional(readOnly = true)
    public List<InstallmentResponse> getInstallments(String loanId) {
        return installmentRepo.findByAgreementUUIDOrderByInstallmentNumberAsc(loanId).stream()
                .map(LoanServicingService::toInstallmentResponse)
                .toList();
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public InstallmentResponse assessFee(String loanId, FeeAssessmentRequest req) {
        agreementRepo.findByAgreementUUIDForUpdate(loanId)
                .orElseThrow(() -> new IllegalArgumentException("Loan not found: " + loanId));
        if (req.feeAmount() == null || req.feeAmount().signum() <= 0) {
            throw new IllegalArgumentException("feeAmount must be > 0");
        }
        LoanInstallment installment = installmentRepo
                .findByAgreementUUIDAndInstallmentNumber(loanId, req.installmentNumber())
                .orElseThrow(() -> new IllegalArgumentException("Installment not found: " + req.installmentNumber()));
        installment.setFeeDue(installment.getFeeDue().add(req.feeAmount()).setScale(2, RoundingMode.HALF_UP));
        LoanInstallment saved = installmentRepo.save(installment);
        return toInstallmentResponse(saved);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public RepaymentResponse applyRepayment(String loanId, RepaymentRequest req, String headerIdempotencyKey) {
        String txRef = resolveReference(req.transactionReference(), headerIdempotencyKey);
        if (req.amount() == null || req.amount().signum() <= 0 || req.amount().scale() > 2) {
            throw new IllegalArgumentException("amount must be > 0 with scale <= 2");
        }
        BigDecimal amount = req.amount().setScale(2, RoundingMode.HALF_UP);
        String currency = normalizeCurrency(req.currency());
        LocalDate paymentDate = req.paymentDate() != null ? req.paymentDate() : LocalDate.now();
        String fingerprint = fingerprint(loanId, amount, currency, paymentDate);

        Optional<LoanPaymentAllocation> existingOpt = allocationRepo.findByTransactionReference(txRef);
        if (existingOpt.isPresent()) {
            LoanPaymentAllocation existing = existingOpt.get();
            if (!existing.getRequestFingerprint().equals(fingerprint)) {
                throw new LoanIdempotencyConflictException("Idempotency conflict for transactionReference " + txRef);
            }
            LoanAgreement existingLoan = agreementRepo.findByAgreementUUID(loanId)
                    .orElseThrow(() -> new IllegalArgumentException("Loan not found: " + loanId));
            return toRepaymentResponse(existing, existingLoan, true);
        }

        LoanAgreement loan = agreementRepo.findByAgreementUUIDForUpdate(loanId)
                .orElseThrow(() -> new IllegalArgumentException("Loan not found: " + loanId));
        String expectedCurrency = loanCurrency(loan);
        if (!expectedCurrency.equals(currency)) {
            throw new IllegalArgumentException("Currency mismatch: payment=" + currency + ", loan=" + expectedCurrency);
        }

        List<LoanInstallment> installments = installmentRepo.findByAgreementUUIDOrderByInstallmentNumberAsc(loanId);
        List<LoanInstallment> targets = selectTargetInstallments(installments, req.installmentNumber());

        BigDecimal remaining = amount;
        BigDecimal feeAllocTotal = ZERO;
        BigDecimal interestAllocTotal = ZERO;
        BigDecimal principalAllocTotal = ZERO;
        LoanInstallment primaryInstallment = targets.isEmpty() ? null : targets.get(0);

        for (LoanInstallment inst : targets) {
            if (remaining.signum() <= 0) {
                break;
            }
            BigDecimal feeAlloc = remaining.min(inst.remainingFee());
            inst.setFeePaid(inst.getFeePaid().add(feeAlloc).setScale(2, RoundingMode.HALF_UP));
            remaining = remaining.subtract(feeAlloc);
            feeAllocTotal = feeAllocTotal.add(feeAlloc);

            BigDecimal intAlloc = remaining.min(inst.remainingInterest());
            inst.setInterestPaid(inst.getInterestPaid().add(intAlloc).setScale(2, RoundingMode.HALF_UP));
            remaining = remaining.subtract(intAlloc);
            interestAllocTotal = interestAllocTotal.add(intAlloc);

            BigDecimal prinAlloc = remaining.min(inst.remainingPrincipal());
            inst.setPrincipalPaid(inst.getPrincipalPaid().add(prinAlloc).setScale(2, RoundingMode.HALF_UP));
            remaining = remaining.subtract(prinAlloc);
            principalAllocTotal = principalAllocTotal.add(prinAlloc);

            if (inst.isFullyPaid()) {
                inst.setStatus(InstallmentStatus.PAID);
            } else if (feeAlloc.signum() > 0 || intAlloc.signum() > 0 || prinAlloc.signum() > 0) {
                inst.setStatus(InstallmentStatus.PARTIALLY_PAID);
            }
            installmentRepo.save(inst);
        }

        BigDecimal suspenseAlloc = remaining.max(ZERO).setScale(2, RoundingMode.HALF_UP);
        BigDecimal updatedPrincipal = loan.getLoanAmount()
                .subtract(principalAllocTotal)
                .max(ZERO)
                .setScale(2, RoundingMode.HALF_UP);
        loan.setLoanAmount(updatedPrincipal);
        recalculateDelinquency(loan, installments, paymentDate);
        agreementRepo.save(loan);

        LoanPaymentAllocation allocation = new LoanPaymentAllocation();
        allocation.setTransactionReference(txRef);
        allocation.setAgreementUUID(loanId);
        allocation.setInstallmentNumber(primaryInstallment != null ? primaryInstallment.getInstallmentNumber() : null);
        allocation.setCurrency(currency);
        allocation.setTotalAmount(amount);
        allocation.setFeeAllocated(feeAllocTotal.setScale(2, RoundingMode.HALF_UP));
        allocation.setInterestAllocated(interestAllocTotal.setScale(2, RoundingMode.HALF_UP));
        allocation.setPrincipalAllocated(principalAllocTotal.setScale(2, RoundingMode.HALF_UP));
        allocation.setSuspenseAllocated(suspenseAlloc);
        allocation.setInstallmentStatus(primaryInstallment != null ? primaryInstallment.getStatus() : InstallmentStatus.PAID);
        allocation.setRequestFingerprint(fingerprint);
        allocation.setPaymentDate(paymentDate);
        allocationRepo.save(allocation);

        writeOutbox("LOAN_AGREEMENT", loanId, "PaymentApplied", Map.of(
                "transactionReference", txRef,
                "agreementUUID", loanId,
                "feeAllocated", allocation.getFeeAllocated(),
                "interestAllocated", allocation.getInterestAllocated(),
                "principalAllocated", allocation.getPrincipalAllocated(),
                "suspenseAllocated", allocation.getSuspenseAllocated(),
                "outstandingPrincipal", updatedPrincipal
        ));

        return toRepaymentResponse(allocation, loan, false);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ReversalResponse reversePayment(String loanId, String originalTxRef, ReversalRequest req) {
        LoanAgreement loan = agreementRepo.findByAgreementUUIDForUpdate(loanId)
                .orElseThrow(() -> new IllegalArgumentException("Loan not found: " + loanId));
        LoanPaymentAllocation allocation = allocationRepo.findByTransactionReference(originalTxRef)
                .orElseThrow(() -> new IllegalArgumentException("Payment allocation not found: " + originalTxRef));
        if (!loanId.equals(allocation.getAgreementUUID())) {
            throw new IllegalArgumentException("Payment allocation does not belong to loan " + loanId);
        }

        LocalDate businessDate = req != null && req.businessDate() != null ? req.businessDate() : LocalDate.now();
        if (allocation.isReversed()) {
            LoanInstallment inst = allocation.getInstallmentNumber() != null
                    ? installmentRepo.findByAgreementUUIDAndInstallmentNumber(loanId, allocation.getInstallmentNumber()).orElse(null)
                    : null;
            return new ReversalResponse(
                    originalTxRef,
                    allocation.getReversalReference(),
                    inst != null ? inst.getStatus().name() : InstallmentStatus.SCHEDULED.name(),
                    allocation.getPrincipalAllocated().setScale(2, RoundingMode.HALF_UP),
                    loan.getLoanAmount().setScale(2, RoundingMode.HALF_UP),
                    true);
        }

        LoanInstallment inst = allocation.getInstallmentNumber() != null
                ? installmentRepo.findByAgreementUUIDAndInstallmentNumber(loanId, allocation.getInstallmentNumber()).orElse(null)
                : null;
        if (inst != null) {
            inst.setFeePaid(inst.getFeePaid().subtract(allocation.getFeeAllocated()).max(ZERO).setScale(2, RoundingMode.HALF_UP));
            inst.setInterestPaid(inst.getInterestPaid().subtract(allocation.getInterestAllocated()).max(ZERO).setScale(2, RoundingMode.HALF_UP));
            inst.setPrincipalPaid(inst.getPrincipalPaid().subtract(allocation.getPrincipalAllocated()).max(ZERO).setScale(2, RoundingMode.HALF_UP));
            boolean pastGrace = businessDate.isAfter(inst.getDueDate().plusDays(gracePeriodDays));
            inst.setStatus(pastGrace ? InstallmentStatus.OVERDUE : InstallmentStatus.SCHEDULED);
            installmentRepo.save(inst);
        }

        BigDecimal restoredPrincipal = loan.getLoanAmount()
                .add(allocation.getPrincipalAllocated())
                .setScale(2, RoundingMode.HALF_UP);
        loan.setLoanAmount(restoredPrincipal);
        List<LoanInstallment> allInstallments = installmentRepo.findByAgreementUUIDOrderByInstallmentNumberAsc(loanId);
        recalculateDelinquency(loan, allInstallments, businessDate);
        agreementRepo.save(loan);

        String reversalRef = originalTxRef + "-REV";
        allocation.setReversed(true);
        allocation.setReversalReference(reversalRef);
        allocationRepo.save(allocation);

        writeOutbox("LOAN_AGREEMENT", loanId, "PaymentReversed", Map.of(
                "originalTransactionReference", originalTxRef,
                "reversalReference", reversalRef,
                "agreementUUID", loanId,
                "restoredPrincipal", allocation.getPrincipalAllocated(),
                "outstandingPrincipal", restoredPrincipal,
                "reason", req != null && req.reason() != null ? req.reason() : "reversal"
        ));

        return new ReversalResponse(
                originalTxRef,
                reversalRef,
                inst != null ? inst.getStatus().name() : InstallmentStatus.SCHEDULED.name(),
                allocation.getPrincipalAllocated().setScale(2, RoundingMode.HALF_UP),
                restoredPrincipal,
                false);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public AccrualResponse runDailyAccrual(String loanId, EodDateRequest req) {
        LocalDate businessDate = req != null && req.businessDate() != null ? req.businessDate() : LocalDate.now();
        LoanAgreement loan = agreementRepo.findByAgreementUUIDForUpdate(loanId)
                .orElseThrow(() -> new IllegalArgumentException("Loan not found: " + loanId));

        Optional<LoanAccrualEntry> existing = accrualRepo.findByAgreementUUIDAndBusinessDate(loanId, businessDate);
        if (existing.isPresent()) {
            return new AccrualResponse(
                    loanId,
                    businessDate,
                    existing.get().getAccruedAmount().setScale(2, RoundingMode.HALF_UP),
                    loan.getAccruedInterest().setScale(2, RoundingMode.HALF_UP),
                    existing.get().getDayCountConvention(),
                    true);
        }

        BigDecimal rate = loan.getInterestRate() != null ? loan.getInterestRate() : BigDecimal.ZERO;
        BigDecimal dailyAccrued = loan.getLoanAmount()
                .multiply(rate)
                .divide(DAYS_IN_YEAR, 2, RoundingMode.HALF_UP);
        BigDecimal totalAccrued = loan.getAccruedInterest().add(dailyAccrued).setScale(2, RoundingMode.HALF_UP);
        loan.setAccruedInterest(totalAccrued);
        agreementRepo.save(loan);

        LoanAccrualEntry entry = new LoanAccrualEntry();
        entry.setAgreementUUID(loanId);
        entry.setBusinessDate(businessDate);
        entry.setAccruedAmount(dailyAccrued);
        entry.setDayCountConvention("ACTUAL_365");
        accrualRepo.save(entry);

        writeOutbox("LOAN_AGREEMENT", loanId, "InterestAccrued", Map.of(
                "agreementUUID", loanId,
                "businessDate", businessDate.toString(),
                "dailyAccruedAmount", dailyAccrued,
                "totalAccruedInterest", totalAccrued,
                "dayCountConvention", "ACTUAL_365"
        ));

        return new AccrualResponse(loanId, businessDate, dailyAccrued, totalAccrued, "ACTUAL_365", false);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public DelinquencyEodResponse runEndOfDayDelinquency(String loanId, EodDateRequest req) {
        LocalDate businessDate = req != null && req.businessDate() != null ? req.businessDate() : LocalDate.now();
        LoanAgreement loan = agreementRepo.findByAgreementUUIDForUpdate(loanId)
                .orElseThrow(() -> new IllegalArgumentException("Loan not found: " + loanId));
        List<LoanInstallment> installments = installmentRepo.findByAgreementUUIDOrderByInstallmentNumberAsc(loanId);

        int maxDpd = 0;
        BigDecimal lateFeeAssessedNow = ZERO;
        boolean notificationEmitted = false;

        for (LoanInstallment inst : installments) {
            if (inst.getStatus() == InstallmentStatus.PAID || inst.getStatus() == InstallmentStatus.CANCELLED) {
                continue;
            }
            if (businessDate.isAfter(inst.getDueDate().plusDays(gracePeriodDays))) {
                inst.setStatus(InstallmentStatus.OVERDUE);
                int dpd = (int) ChronoUnit.DAYS.between(inst.getDueDate(), businessDate);
                maxDpd = Math.max(maxDpd, dpd);

                boolean alreadyRecorded = inst.isLateFeeAssessed()
                        || eodRunRepo.existsByAgreementUUIDAndInstallmentNumberAndActionType(
                                loanId, inst.getInstallmentNumber(), "LATE_FEE");
                if (!alreadyRecorded) {
                    BigDecimal fee = computeLateFee(inst);
                    inst.setFeeDue(inst.getFeeDue().add(fee).setScale(2, RoundingMode.HALF_UP));
                    inst.setLateFeeAssessed(true);
                    lateFeeAssessedNow = lateFeeAssessedNow.add(fee).setScale(2, RoundingMode.HALF_UP);

                    LoanEodRun run = new LoanEodRun();
                    run.setAgreementUUID(loanId);
                    run.setInstallmentNumber(inst.getInstallmentNumber());
                    run.setBusinessDate(businessDate);
                    run.setActionType("LATE_FEE");
                    run.setFeeAmount(fee);
                    eodRunRepo.save(run);

                    writeOutbox("LOAN_AGREEMENT", loanId, "OverdueNoticeIssued", Map.of(
                            "agreementUUID", loanId,
                            "installmentNumber", inst.getInstallmentNumber(),
                            "businessDate", businessDate.toString(),
                            "daysPastDue", dpd,
                            "lateFeeAssessed", fee
                    ));
                    notificationEmitted = true;
                }
                installmentRepo.save(inst);
            }
        }

        loan.setDaysPastDue(maxDpd);
        loan.setDelinquencyStatus(maxDpd > 0 ? DelinquencyStatus.OVERDUE : DelinquencyStatus.CURRENT);
        agreementRepo.save(loan);

        BigDecimal totalLateFeesDue = installments.stream()
                .filter(LoanInstallment::isLateFeeAssessed)
                .map(LoanInstallment::remainingFee)
                .reduce(ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        return new DelinquencyEodResponse(
                loanId,
                businessDate,
                loan.getDelinquencyStatus().name(),
                loan.getDaysPastDue(),
                lateFeeAssessedNow,
                totalLateFeesDue,
                notificationEmitted);
    }

    private List<LoanInstallment> buildAmortizationSchedule(
            String loanId, BigDecimal principal, BigDecimal annualRatePercent, int count, LocalDate firstDueDate) {
        List<LoanInstallment> schedule = new ArrayList<>(count);
        BigDecimal rate = annualRatePercent != null ? annualRatePercent : BigDecimal.ZERO;
        BigDecimal monthlyRate = rate.divide(BigDecimal.valueOf(1200), MathContext.DECIMAL64);
        BigDecimal remaining = principal;

        BigDecimal emi;
        if (monthlyRate.signum() == 0) {
            emi = principal.divide(BigDecimal.valueOf(count), 2, RoundingMode.HALF_UP);
        } else {
            BigDecimal onePlusR = BigDecimal.ONE.add(monthlyRate, MathContext.DECIMAL64);
            BigDecimal pow = onePlusR.pow(count, MathContext.DECIMAL64);
            BigDecimal numerator = principal.multiply(monthlyRate, MathContext.DECIMAL64).multiply(pow, MathContext.DECIMAL64);
            BigDecimal denominator = pow.subtract(BigDecimal.ONE, MathContext.DECIMAL64);
            emi = numerator.divide(denominator, 2, RoundingMode.HALF_UP);
        }

        for (int i = 1; i <= count; i++) {
            LoanInstallment inst = new LoanInstallment();
            inst.setAgreementUUID(loanId);
            inst.setInstallmentNumber(i);
            inst.setDueDate(firstDueDate.plusMonths(i - 1L));
            BigDecimal interestDue = monthlyRate.signum() == 0
                    ? ZERO
                    : remaining.multiply(monthlyRate).setScale(2, RoundingMode.HALF_UP);
            BigDecimal principalDue = (i == count)
                    ? remaining.setScale(2, RoundingMode.HALF_UP)
                    : emi.subtract(interestDue).min(remaining).setScale(2, RoundingMode.HALF_UP);
            inst.setFeeDue(ZERO);
            inst.setInterestDue(interestDue);
            inst.setPrincipalDue(principalDue);
            inst.setStatus(InstallmentStatus.SCHEDULED);
            remaining = remaining.subtract(principalDue).max(ZERO);
            schedule.add(inst);
        }
        return schedule;
    }

    private List<LoanInstallment> selectTargetInstallments(List<LoanInstallment> all, Integer explicitNumber) {
        if (explicitNumber != null) {
            return all.stream()
                    .filter(i -> explicitNumber.equals(i.getInstallmentNumber()))
                    .toList();
        }
        return all.stream()
                .filter(i -> i.getStatus() != InstallmentStatus.PAID && i.getStatus() != InstallmentStatus.CANCELLED)
                .toList();
    }

    private void recalculateDelinquency(LoanAgreement loan, List<LoanInstallment> installments, LocalDate asOf) {
        int maxDpd = 0;
        for (LoanInstallment inst : installments) {
            if (inst.getStatus() == InstallmentStatus.PAID || inst.getStatus() == InstallmentStatus.CANCELLED) {
                continue;
            }
            if (asOf.isAfter(inst.getDueDate().plusDays(gracePeriodDays))) {
                int dpd = (int) ChronoUnit.DAYS.between(inst.getDueDate(), asOf);
                maxDpd = Math.max(maxDpd, dpd);
            }
        }
        loan.setDaysPastDue(maxDpd);
        loan.setDelinquencyStatus(maxDpd > 0 ? DelinquencyStatus.OVERDUE : DelinquencyStatus.CURRENT);
    }

    private BigDecimal computeLateFee(LoanInstallment inst) {
        if ("PERCENT".equalsIgnoreCase(lateFeeType)) {
            BigDecimal unpaid = inst.remainingPrincipal().add(inst.remainingInterest());
            return unpaid.multiply(lateFeeAmount).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        }
        return lateFeeAmount.setScale(2, RoundingMode.HALF_UP);
    }

    private void writeOutbox(String aggregateType, String aggregateId, String eventType, Map<String, Object> payload) {
        OutboxLoanEvent event = new OutboxLoanEvent();
        event.setAggregateType(aggregateType);
        event.setAggregateId(aggregateId);
        event.setEventType(eventType);
        event.setPayload(toJson(payload));
        outboxRepo.save(event);
    }

    private String toJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize outbox payload", e);
        }
    }

    private static String loanCurrency(LoanAgreement loan) {
        return loan.getLoanCurrency() != null ? loan.getLoanCurrency().name() : "USD";
    }

    private static String resolveReference(String bodyRef, String headerKey) {
        if (bodyRef != null && !bodyRef.isBlank()) {
            return bodyRef.trim();
        }
        if (headerKey != null && !headerKey.isBlank()) {
            return headerKey.trim();
        }
        throw new IllegalArgumentException("transactionReference or Idempotency-Key is required");
    }

    private static String normalizeCurrency(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("currency must be a 3-letter ISO code");
        }
        String ccy = raw.trim().toUpperCase(Locale.ROOT);
        if (ccy.length() != 3 || !ccy.chars().allMatch(Character::isLetter)) {
            throw new IllegalArgumentException("currency must be a 3-letter ISO code");
        }
        return ccy;
    }

    private static String fingerprint(String loanId, BigDecimal amount, String currency, LocalDate paymentDate) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            String raw = loanId + "|" + amount.toPlainString() + "|" + currency + "|" + paymentDate;
            return HexFormat.of().formatHex(md.digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private static InstallmentResponse toInstallmentResponse(LoanInstallment inst) {
        return new InstallmentResponse(
                inst.getInstallmentNumber(),
                inst.getDueDate(),
                inst.getFeeDue(),
                inst.getInterestDue(),
                inst.getPrincipalDue(),
                inst.getFeePaid(),
                inst.getInterestPaid(),
                inst.getPrincipalPaid(),
                inst.getStatus().name(),
                inst.isLateFeeAssessed());
    }

    private static RepaymentResponse toRepaymentResponse(
            LoanPaymentAllocation alloc, LoanAgreement loan, boolean replayed) {
        return new RepaymentResponse(
                alloc.getTransactionReference(),
                alloc.getAgreementUUID(),
                alloc.getCurrency(),
                alloc.getFeeAllocated(),
                alloc.getInterestAllocated(),
                alloc.getPrincipalAllocated(),
                alloc.getSuspenseAllocated(),
                alloc.getInstallmentStatus().name(),
                loan.getLoanAmount().setScale(2, RoundingMode.HALF_UP),
                loan.getDelinquencyStatus().name(),
                loan.getDaysPastDue(),
                ZERO,
                replayed);
    }
}
