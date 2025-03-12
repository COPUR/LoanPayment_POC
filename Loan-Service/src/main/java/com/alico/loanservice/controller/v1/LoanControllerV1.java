package com.alico.loanservice.controller.v1;

import com.alico.loanservice.dto.LoanRequestDto;
import com.alico.loanservice.dto.LoanResponseDto;
import com.alico.loanservice.dto.LoanUpdateRequestDto;
import com.alico.loanservice.service.LoanService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/loan")
@Tag(name = "Loan API v1", description = "Loan management endpoints v1")
public class LoanControllerV1 {

    private final LoanService loanService;

    public LoanControllerV1(LoanService loanService) {
        this.loanService = loanService;
    }

    @Operation(summary = "Create a new loan")
    @PostMapping
    public ResponseEntity<LoanResponseDto> createLoan(@RequestBody LoanRequestDto request) {
        LoanResponseDto response = loanService.createLoan(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @Operation(summary = "Get loan details")
    @GetMapping("/{loanId}")
    public ResponseEntity<LoanResponseDto> getLoanDetails(
            @PathVariable String loanId,
            @RequestParam(name = "object", defaultValue = "all") String objectType) {
        return ResponseEntity.ok(loanService.fetchLoanDetails(loanId, objectType));
    }

    @Operation(summary = "Update an existing loan")
    @PutMapping("/{loanId}")
    public ResponseEntity<LoanResponseDto> updateLoan(
            @PathVariable String loanId,
            @RequestBody LoanUpdateRequestDto updateRequest) {
        return ResponseEntity.ok(loanService.updateLoan(loanId, updateRequest));
    }
}
