package com.alico.currentaccount.controller;

import com.alico.currentaccount.dto.CurrentAccountDtos.*;
import com.alico.currentaccount.exception.*;
import com.alico.currentaccount.service.CurrentAccountFacade;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/accounts")
public class CurrentAccountController {

    private final CurrentAccountFacade facade;

    public CurrentAccountController(CurrentAccountFacade facade) {
        this.facade = facade;
    }

    @PostMapping
    public ResponseEntity<AccountResponse> createAccount(@Valid @RequestBody CreateAccountRequest req)
            throws InvalidPostingRequestException {
        return ResponseEntity.status(HttpStatus.CREATED).body(facade.createAccount(req));
    }

    @GetMapping("/{accountId}")
    public ResponseEntity<AccountResponse> getAccount(@PathVariable String accountId) {
        return ResponseEntity.ok(facade.getAccount(accountId));
    }

    @PostMapping("/{accountId}/debits")
    public ResponseEntity<AccountPostingResponse> postDebit(
            @PathVariable String accountId,
            @Valid @RequestBody DebitRequest req)
            throws InsufficientFundsException, AccountInactiveException, InvalidPostingRequestException {
        DebitRequest scoped = new DebitRequest(accountId, req.transactionReference(), req.amount(), req.currency());
        return ResponseEntity.ok(facade.debit(scoped));
    }

    @PostMapping("/{accountId}/credits")
    public ResponseEntity<AccountPostingResponse> postCredit(
            @PathVariable String accountId,
            @Valid @RequestBody CreditRequest req)
            throws AccountInactiveException, InvalidPostingRequestException {
        CreditRequest scoped = new CreditRequest(accountId, req.transactionReference(), req.amount(), req.currency());
        return ResponseEntity.ok(facade.creditDisbursement(scoped));
    }

    @PostMapping("/reversals")
    public ResponseEntity<AccountPostingResponse> postReversal(@Valid @RequestBody ReversalRequest req)
            throws AccountInactiveException, InvalidPostingRequestException {
        return ResponseEntity.ok(facade.creditReversal(req.originalTransactionReference()));
    }

    @PostMapping("/transfers")
    public ResponseEntity<TransferResponse> postTransfer(@Valid @RequestBody TransferRequest req)
            throws InsufficientFundsException, AccountInactiveException, InvalidPostingRequestException {
        return ResponseEntity.ok(facade.transfer(req));
    }
}
