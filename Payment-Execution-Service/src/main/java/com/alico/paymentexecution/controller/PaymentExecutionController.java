package com.alico.paymentexecution.controller;

import com.alico.paymentexecution.dto.PaymentExecutionDtos.CompensationAuditResponse;
import com.alico.paymentexecution.dto.PaymentExecutionDtos.PaymentControlRecordResponse;
import com.alico.paymentexecution.dto.PaymentExecutionDtos.RepaymentExecutionRequest;
import com.alico.paymentexecution.service.PaymentExecutionCoordinator;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.NoSuchElementException;

@RestController
@RequestMapping("/api/v1/payment-executions")
public class PaymentExecutionController {

    private final PaymentExecutionCoordinator coordinator;

    public PaymentExecutionController(PaymentExecutionCoordinator coordinator) {
        this.coordinator = coordinator;
    }

    @PostMapping
    public ResponseEntity<PaymentControlRecordResponse> execute(@Valid @RequestBody RepaymentExecutionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(coordinator.executeRepayment(request));
    }

    @GetMapping("/{transactionReference}")
    public ResponseEntity<PaymentControlRecordResponse> getByReference(@PathVariable String transactionReference) {
        return ResponseEntity.ok(coordinator.getControlRecord(transactionReference));
    }

    @GetMapping("/{transactionReference}/compensation-audit")
    public ResponseEntity<CompensationAuditResponse> getCompensationAudit(@PathVariable String transactionReference) {
        return ResponseEntity.ok(coordinator.getCompensationAudit(transactionReference));
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<Map<String, String>> handleNotFound(NoSuchElementException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", ex.getMessage()));
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Map<String, String>> handleConflict(IllegalStateException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", ex.getMessage()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleBadRequest(IllegalArgumentException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("error", ex.getMessage()));
    }

    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<Map<String, String>> handleDomainFailure(RuntimeException ex) {
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(Map.of("error", ex.getMessage()));
    }
}
