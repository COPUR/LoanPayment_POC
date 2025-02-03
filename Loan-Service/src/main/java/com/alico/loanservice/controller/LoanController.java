package com.alico.loanservice.controller;

import com.alico.loanservice.dto.LoanRequestDto;
import com.alico.loanservice.dto.LoanResponseDto;
import com.alico.loanservice.entity.LoanAgreement;
import com.alico.loanservice.service.LoanService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/loan")
public class LoanController {

    private final LoanService loanService;

    public LoanController(LoanService loanService) {
        this.loanService = loanService;
    }

    @Operation(summary = "Initiate a new loan and return a LoanAgreement",
            responses = {
                    @ApiResponse(responseCode = "201", description="Loan created"),
                    @ApiResponse(responseCode = "409", description="Conflict if loan with same UUID already exists"),
                    @ApiResponse(responseCode = "400", description="Validation or Bad Request")
            })
    @PostMapping
    public ResponseEntity<LoanResponseDto> createLoan(@RequestBody LoanRequestDto request) {
        LoanResponseDto response = loanService.createLoan(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(response);
    }

    @Operation(summary = "Fetch loan agreement details or loan execution by {loanId} and optional query param")
    @GetMapping("/{loanId}")
    public ResponseEntity<?> getLoanDetails(
            @PathVariable("loanId") String loanId,
            @RequestParam(name="object", required=false, defaultValue="agreement") String objectType
    ) {
        // e.g. objectType = "execution" or "agreement" or "redistribution"
        return ResponseEntity.ok(loanService.fetchLoanDetails(loanId, objectType));
    }
}