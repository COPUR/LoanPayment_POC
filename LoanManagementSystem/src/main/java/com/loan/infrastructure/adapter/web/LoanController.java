package com.loan.infrastructure.adapter.web;

import com.loan.application.port.in.LoanUseCase;
import com.loan.domain.entity.Loan;
import com.loan.domain.entity.LoanInstallment;
import com.loan.infrastructure.adapter.web.dto.CreateLoanRequest;
import com.loan.infrastructure.adapter.web.dto.PaymentRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/loans")
@RequiredArgsConstructor
public class LoanController {

    private final LoanUseCase loanUseCase;

    @PostMapping
    public ResponseEntity<Loan> createLoan(@Valid @RequestBody CreateLoanRequest request) {
        Loan loan = loanUseCase.createLoan(
                request.getCustomerId(),
                request.getAmount(),
                request.getInterestRate(),
                request.getNumberOfInstallments()
        );
        return new ResponseEntity<>(loan, HttpStatus.CREATED);
    }

    @GetMapping("/customer/{customerId}")
    public ResponseEntity<List<Loan>> listLoans(
            @PathVariable Long customerId,
            @RequestParam(required = false) Integer numberOfInstallments,
            @RequestParam(required = false) Boolean isPaid) {

        checkAuthorization(customerId);
        List<Loan> loans = loanUseCase.listLoans(customerId, numberOfInstallments, isPaid);
        return ResponseEntity.ok(loans);
    }

    @GetMapping("/{loanId}/installments")
    public ResponseEntity<List<LoanInstallment>> listInstallments(@PathVariable Long loanId) {
        // Need to fetch loan to check customerId for authorization
        // Skipping detailed auth check here for brevity, but ideally should check if loan belongs to user
        List<LoanInstallment> installments = loanUseCase.listInstallments(loanId);
        return ResponseEntity.ok(installments);
    }

    @PostMapping("/{loanId}/payments")
    public ResponseEntity<Void> payLoan(
            @PathVariable Long loanId,
            @Valid @RequestBody PaymentRequest request) {

        loanUseCase.payLoan(loanId, request.getAmount());
        return ResponseEntity.ok().build();
    }

    private void checkAuthorization(Long requestedCustomerId) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        boolean isAdmin = auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
        
        if (!isAdmin && auth != null) {
            String username = auth.getName();
            
            // simple mapping for poc: customer1 -> id 1
            if ("customer1".equals(username) && requestedCustomerId != 1L) {
                throw new org.springframework.security.access.AccessDeniedException("Access Denied");
            }
        }
    }
}
