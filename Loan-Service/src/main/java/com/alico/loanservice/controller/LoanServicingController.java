package com.alico.loanservice.controller;

import com.alico.loanservice.dto.LoanServicingDtos.*;
import com.alico.loanservice.service.LoanIdempotencyConflictException;
import com.alico.loanservice.service.LoanServicingService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/loan")
public class LoanServicingController {

    private final LoanServicingService servicingService;

    public LoanServicingController(LoanServicingService servicingService) {
        this.servicingService = servicingService;
    }

    @PostMapping("/{loanId}/disburse")
    public ResponseEntity<DisbursementResponse> disburse(
            @PathVariable String loanId,
            @RequestBody DisbursementRequest request) {
        return ResponseEntity.ok(servicingService.disburseSingleTranche(loanId, request));
    }

    @GetMapping("/{loanId}/installments")
    public ResponseEntity<List<InstallmentResponse>> installments(@PathVariable String loanId) {
        return ResponseEntity.ok(servicingService.getInstallments(loanId));
    }

    @PostMapping("/{loanId}/fees")
    public ResponseEntity<InstallmentResponse> assessFee(
            @PathVariable String loanId,
            @RequestBody FeeAssessmentRequest request) {
        return ResponseEntity.ok(servicingService.assessFee(loanId, request));
    }

    @PostMapping("/{loanId}/repayments")
    public ResponseEntity<RepaymentResponse> applyRepayment(
            @PathVariable String loanId,
            @RequestBody RepaymentRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        return ResponseEntity.ok(servicingService.applyRepayment(loanId, request, idempotencyKey));
    }

    @PostMapping("/{loanId}/repayments/{transactionReference}/reverse")
    public ResponseEntity<ReversalResponse> reverseRepayment(
            @PathVariable String loanId,
            @PathVariable String transactionReference,
            @RequestBody(required = false) ReversalRequest request) {
        return ResponseEntity.ok(servicingService.reversePayment(loanId, transactionReference, request));
    }

    @PostMapping("/{loanId}/accruals/eod")
    public ResponseEntity<AccrualResponse> runDailyAccrual(
            @PathVariable String loanId,
            @RequestBody(required = false) EodDateRequest request) {
        return ResponseEntity.ok(servicingService.runDailyAccrual(loanId, request));
    }

    @PostMapping("/{loanId}/delinquency/eod")
    public ResponseEntity<DelinquencyEodResponse> runDelinquencyEod(
            @PathVariable String loanId,
            @RequestBody(required = false) EodDateRequest request) {
        return ResponseEntity.ok(servicingService.runEndOfDayDelinquency(loanId, request));
    }

    @ExceptionHandler(LoanIdempotencyConflictException.class)
    public ResponseEntity<Map<String, String>> handleConflict(LoanIdempotencyConflictException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", ex.getMessage()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleBadRequest(IllegalArgumentException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("error", ex.getMessage()));
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Map<String, String>> handleIllegalState(IllegalStateException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", ex.getMessage()));
    }
}
