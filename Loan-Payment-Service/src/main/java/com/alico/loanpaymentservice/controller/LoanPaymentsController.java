package com.alico.loanpaymentservice.controller;

import com.alico.loanpaymentservice.dto.*;
import com.alico.loanpaymentservice.entity.LoanPaymentArrangement;
import com.alico.loanpaymentservice.service.LoanPaymentService;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/payment/loan")
public class LoanPaymentsController {

    private final LoanPaymentService service;

    public LoanPaymentsController(LoanPaymentService service) {
        this.service = service;
    }

    @Operation(summary = "Create a new loan-payment arrangement")
    @PostMapping("/arrangement")
    public ResponseEntity<LoanPaymentArrangementDto> createArrangement(
            @RequestBody LoanPaymentArrangementCreateRequestDto dto) {

        LoanPaymentArrangement arrangement = service.createArrangement(dto);
        LoanPaymentArrangementDto responseDto = toDto(arrangement);
        // Return 201
        return ResponseEntity.status(HttpStatus.CREATED).body(responseDto);
    }

    @Operation(summary = "Get details of a loan-payment arrangement")
    @GetMapping("/arrangement/{arrangementUUID}")
    public ResponseEntity<LoanPaymentArrangementDto> getArrangement(
            @PathVariable("arrangementUUID") String arrangementUUID) {

        LoanPaymentArrangement arrangement = service.getArrangement(arrangementUUID);
        return ResponseEntity.ok(toDto(arrangement));
    }

    @Operation(summary = "Update an existing loan-payment arrangement (concurrency check)")
    @PutMapping("/arrangement/{arrangementUUID}")
    public ResponseEntity<LoanPaymentArrangementDto> updateArrangement(
            @PathVariable String arrangementUUID,
            @RequestBody LoanPaymentArrangementUpdateRequestDto dto,
            @RequestHeader(value = "If-Match", required = false) String ifMatchHeader
    ) {
        // If we rely on "If-Match" for concurrency, parse it to a Long
        if (ifMatchHeader != null && dto.getArrangementVersion() == null) {
            dto.setArrangementVersion(Long.valueOf(ifMatchHeader));
        }

        LoanPaymentArrangement arrangement = service.updateArrangement(arrangementUUID, dto);
        return ResponseEntity.ok(toDto(arrangement));
    }

    @Operation(summary = "Submit a payment with discount/penalty logic")
    @PostMapping("/submit-payment")
    public ResponseEntity<SubmitPaymentResponseDto> submitPayment(
            @RequestBody SubmitPaymentRequestDto dto,
            @RequestHeader(value = "If-Match", required = false) String ifMatchHeader
    ) {
        if (ifMatchHeader != null && dto.getArrangementVersion() == null) {
            dto.setArrangementVersion(Long.valueOf(ifMatchHeader));
        }

        SubmitPaymentResponseDto response = service.submitPayment(dto);

        // Provide updated ETag if you want the client to see new version
        HttpHeaders headers = new HttpHeaders();
        headers.set("ETag", String.valueOf(response.getUpdatedArrangementVersion()));

        return new ResponseEntity<>(response, headers, HttpStatus.OK);
    }

    private LoanPaymentArrangementDto toDto(LoanPaymentArrangement e) {
        return LoanPaymentArrangementDto.builder()
                .arrangementUUID(e.getArrangementUUID())
                .loanAgreementUUID(e.getLoanAgreementUUID())
                .totalAmount(e.getTotalAmount())
                .remainingAmount(e.getRemainingAmount())
                .paidAmount(e.getPaidAmount())
                .installmentSize(e.getInstallmentSize())
                .expectedPaymentDate(e.getExpectedPaymentDate())
                .arrangementVersion(e.getArrangementVersion())
                .createdAt(e.getCreatedAt())
                .updatedAt(e.getUpdatedAt())
                .build();
    }
}