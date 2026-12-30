package com.alico.loanpaymentservice.controller.v1;

import com.alico.loanpaymentservice.dto.*;
import com.alico.loanpaymentservice.entity.LoanPaymentArrangement;
import com.alico.loanpaymentservice.service.LoanPaymentService;
import com.alico.loanpaymentservice.service.LoanPaymentThresholdService;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;

@RestController("loanPaymentsControllerV1")
@RequestMapping("/api/v1/payment/loan")
public class LoanPaymentsController {

    private final LoanPaymentService service;
    private final LoanPaymentThresholdService thresholdService;
    public LoanPaymentsController(LoanPaymentService service,LoanPaymentThresholdService thresholdService) {
        this.service = service;
        this.thresholdService = thresholdService;
    }

    @Operation(summary = "Create a new loan-payment arrangement")
    @PostMapping("/arrangement")
    public ResponseEntity<LoanPaymentArrangementDto> createArrangement(
            @RequestBody LoanPaymentArrangementCreateRequestDto dto
    ) {
        // STEP 1: Basic logical checks on the fields
        validateArrangementCreateRequest(dto);

        // STEP 2: Business logic checks (read threshold values from thresholdService)
        checkArrangementBusinessRules(dto);

        // If validation passes, call the service to create arrangement
        LoanPaymentArrangement arrangement = service.createArrangement(dto);

        // Convert entity to a response DTO
        LoanPaymentArrangementDto responseDto = toDto(arrangement);

        // Return 201 Created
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
        // Versioning is here:
        // If "If-Match" is provided but arrangementVersion is missing, set arrangementVersion from If-Match
        if (ifMatchHeader != null && dto.getArrangementVersion() == null) {
            dto.setArrangementVersion(Long.valueOf(ifMatchHeader));
        }

        // basic and business validations
         validateArrangementUpdateRequest(dto);
         checkArrangementBusinessRules(dto);

        // Then call the service to update
        LoanPaymentArrangement arrangement = service.updateArrangement(arrangementUUID, dto);

        // Return 200 OK with updated arrangement
        return ResponseEntity.ok(toDto(arrangement));
    }

    @Operation(summary = "Submit a payment with discount/penalty logic")
    @PostMapping("/submit-payment")
    public ResponseEntity<SubmitPaymentResponseDto> submitPayment(
            @RequestBody SubmitPaymentRequestDto dto,
            @RequestHeader(value = "If-Match", required = false) String ifMatchHeader,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey
    ) {
        if (ifMatchHeader != null && dto.getArrangementVersion() == null) {
            dto.setArrangementVersion(Long.valueOf(ifMatchHeader));
        }
        if (idempotencyKey != null && !idempotencyKey.isBlank()
                && (dto.getIdempotencyKey() == null || dto.getIdempotencyKey().isBlank())) {
            dto.setIdempotencyKey(idempotencyKey.trim());
        }
        // basic and business validations
        validateSubmitPaymentRequest(dto);
        checkPaymentBusinessRules(dto);

        // Call the service to submit payment
        SubmitPaymentResponseDto response = service.submitPayment(dto);

        // Provide updated ETag if you want the client to see new version
        HttpHeaders headers = new HttpHeaders();
        headers.set("ETag", String.valueOf(response.getUpdatedArrangementVersion()));

        return new ResponseEntity<>(response, headers, HttpStatus.OK);
    }

    @Operation(summary = "Reverse a settled payment idempotently with -REV suffix")
    @PostMapping("/reverse-payment")
    public ResponseEntity<ReversePaymentResponseDto> reversePayment(
            @RequestBody ReversePaymentRequestDto dto
    ) {
        return ResponseEntity.ok(service.reversePayment(dto));
    }

    /**
     * Non-DomainFunctional - Validation for Required fields specifically a loan-payment arrangement:
     * - loanAgreementUUID must not be null/empty
     * - totalAmount >= 0
     * - installmentSize >= 1
     * - optionally validate expectedPaymentDate if required
     */
    private void validateArrangementCreateRequest(LoanPaymentArrangementCreateRequestDto dto) {
        if (dto.getLoanAgreementUUID() == null || dto.getLoanAgreementUUID().isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "loanAgreementUUID must not be null or empty"
            );
        }
        if (dto.getTotalAmount() == null || dto.getTotalAmount().doubleValue() < 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "totalAmount must be >= 0"
            );
        }
        if (dto.getInstallmentSize() == null || dto.getInstallmentSize() < 1) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "installmentSize must be at least 1"
            );
        }
        // etc  (like non-null expected fields)
    }

    /**
     * Validate mandatory fields for submitPayment:
     * - arrangementUUID must not be null/empty
     * - payAmount must be > 0
     * - arrangementVersion can be validated if required
     */
    private void validateSubmitPaymentRequest(SubmitPaymentRequestDto dto) {
        if (dto.getArrangementUUID() == null || dto.getArrangementUUID().isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "arrangementUUID must not be null or empty"
            );
        }
        if (dto.getPayAmount() == null || dto.getPayAmount().doubleValue() <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "payAmount must be > 0"
            );
        }
        // other fields could be validated, e.g. payDate, etc.
    }
    private void validateArrangementUpdateRequest(LoanPaymentArrangementUpdateRequestDto dto) {
        if (dto.getArrangementVersion() == null || dto.getArrangementVersion() <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "arrangementVersion must be > 0"
            );
        }
        // other fields could be validated, e.g. payDate, etc.
    }

    //Business Logical Checks (Using ThresholdService)
    /**
     * For arrangement update, we can read a threshold like:
     *   "MAX_LOANPAYMENT_TOTAL" => maximum totalAmount
     * If the dto's totalAmount exceeds that threshold, throw 400.
     */
    private void checkArrangementBusinessRules(LoanPaymentArrangementUpdateRequestDto dto) {
        // Example threshold key:
        String maxTotalStr = thresholdService.getThresholdValue("MAX_LOANPAYMENT_TOTAL", "DEFAULT_PRODUCT");
        if (maxTotalStr != null) {
            double maxTotal = Double.parseDouble(maxTotalStr);
            if (dto.getTotalAmount().doubleValue() > maxTotal) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Requested totalAmount exceeds the maximum threshold: " + maxTotal
                );
            }
        }
        // Add more domain constraints if needed:
        // e.g. "MIN_INSTALLMENT_SIZE"
        // or checking a date is before some threshold, etc.
    }
    /**
     * For arrangement creation, we can read a threshold like:
     *   "MAX_LOANPAYMENT_TOTAL" => maximum totalAmount
     * If the dto's totalAmount exceeds that threshold, throw 400.
     */
    private void checkArrangementBusinessRules(LoanPaymentArrangementCreateRequestDto dto) {
        // Example threshold key:
        String maxTotalStr = thresholdService.getThresholdValue("MAX_LOANPAYMENT_TOTAL", "DEFAULT_PRODUCT");
        if (maxTotalStr != null) {
            double maxTotal = Double.parseDouble(maxTotalStr);
            if (dto.getTotalAmount().doubleValue() > maxTotal) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Requested totalAmount exceeds the maximum threshold: " + maxTotal
                );
            }
        }
        // Add more domain constraints if needed:
        // e.g. "MIN_INSTALLMENT_SIZE"
        // or checking a date is before some threshold, etc.
    }

    /**
     * For payment submission, we may read:
     *   "MAX_ONE_TIME_PAY" => maximum single payment
     *   "BONUS_RATE" => discount rate if paying early
     * If payAmount is above the threshold, throw 400, etc.
     */
    private void checkPaymentBusinessRules(SubmitPaymentRequestDto dto) {
        String maxOneTimePay = thresholdService.getThresholdValue("MAX_ONE_TIME_PAY", "DEFAULT_PRODUCT");
        if (maxOneTimePay != null) {
            double maxPay = Double.parseDouble(maxOneTimePay);
            if (dto.getPayAmount().doubleValue() > maxPay) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "payAmount exceeds the maximum allowed single payment: " + maxPay
                );
            }
        }
        // Additional domain logic for discount or penalty
        // e.g. read "EARLY_BONUS_RATE" from threshold, check if isEarly => apply discount
    }


    private LoanPaymentArrangementDto toDto(LoanPaymentArrangement e) {
        return LoanPaymentArrangementDto.builder()
                .arrangementUUID(e.getArrangementUUID())
                .loanAgreementUUID(e.getLoanAgreementUUID())
                .totalAmount(e.getTotalAmount())
                .remainingAmount(e.getRemainingAmount())
                .paidAmount(e.getPaidAmount())
                .unappliedSuspenseAmount(e.getUnappliedSuspense() != null ? e.getUnappliedSuspense() : BigDecimal.ZERO)
                .currency(e.getCurrency() != null ? e.getCurrency() : "USD")
                .installmentSize(e.getInstallmentSize())
                .expectedPaymentDate(e.getExpectedPaymentDate())
                .arrangementVersion(e.getArrangementVersion())
                .createdAt(e.getCreatedAt())
                .updatedAt(e.getUpdatedAt())
                .build();
    }
}