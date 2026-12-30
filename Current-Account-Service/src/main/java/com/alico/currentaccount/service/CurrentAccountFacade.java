package com.alico.currentaccount.service;

import com.alico.currentaccount.domain.PostingDirection;
import com.alico.currentaccount.dto.CurrentAccountDtos.*;
import com.alico.currentaccount.exception.*;
import jakarta.persistence.LockTimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.stereotype.Service;

/**
 * Non-transactional facade wrapping {@link CurrentAccountTransactionalService}:
 * - catches DataIntegrityViolationException outside the rolled-back transaction for concurrent replay resolution
 * - triggers REQUIRES_NEW rejected-debit audit only AFTER the debit transaction has rolled back
 * - maps lock timeout / contention cleanly to LockContentionException (503/409, never 500)
 */
@Service
public class CurrentAccountFacade {

    private static final Logger log = LoggerFactory.getLogger(CurrentAccountFacade.class);

    private final CurrentAccountTransactionalService txService;
    private final DebitAuditService auditService;

    public CurrentAccountFacade(CurrentAccountTransactionalService txService, DebitAuditService auditService) {
        this.txService = txService;
        this.auditService = auditService;
    }

    public AccountResponse createAccount(CreateAccountRequest req) throws InvalidPostingRequestException {
        return txService.createAccount(req);
    }

    public AccountResponse getAccount(String accountId) {
        return txService.getAccount(accountId);
    }

    public AccountPostingResponse debit(DebitRequest req)
            throws InsufficientFundsException, AccountInactiveException, InvalidPostingRequestException {
        try {
            return txService.debitTransactional(req);
        } catch (DataIntegrityViolationException dupRace) {
            return txService.resolveReplay(
                    req.transactionReference(), req.accountId(), PostingDirection.DEBIT, req.amount(), req.currency());
        } catch (InsufficientFundsException e) {
            auditSafely(req, "INSUFFICIENT_FUNDS", e.getMessage());
            throw e;
        } catch (AccountInactiveException e) {
            auditSafely(req, "ACCOUNT_INACTIVE", e.getMessage());
            throw e;
        } catch (InvalidPostingRequestException e) {
            auditSafely(req, "INVALID_POSTING_REQUEST", e.getMessage());
            throw e;
        } catch (PessimisticLockingFailureException | LockTimeoutException lockEx) {
            throw new LockContentionException("Account row lock contention/timeout for " + req.accountId(), lockEx);
        }
    }

    public AccountPostingResponse creditDisbursement(CreditRequest req)
            throws AccountInactiveException, InvalidPostingRequestException {
        try {
            return txService.creditDisbursementTransactional(req);
        } catch (DataIntegrityViolationException dupRace) {
            return txService.resolveReplay(
                    req.transactionReference(), req.accountId(), PostingDirection.CREDIT_DISBURSEMENT, req.amount(), req.currency());
        } catch (PessimisticLockingFailureException | LockTimeoutException lockEx) {
            throw new LockContentionException("Account row lock contention during credit " + req.accountId(), lockEx);
        }
    }

    public AccountPostingResponse creditReversal(String originalTransactionReference)
            throws AccountInactiveException, InvalidPostingRequestException {
        try {
            return txService.creditReversalTransactional(originalTransactionReference);
        } catch (DataIntegrityViolationException dupRace) {
            return txService.getPosting(originalTransactionReference + "-REV");
        } catch (PessimisticLockingFailureException | LockTimeoutException lockEx) {
            throw new LockContentionException("Account row lock contention during reversal " + originalTransactionReference, lockEx);
        }
    }

    public TransferResponse transfer(TransferRequest req)
            throws InsufficientFundsException, AccountInactiveException, InvalidPostingRequestException {
        try {
            return txService.transferBetweenAccounts(req);
        } catch (PessimisticLockingFailureException | LockTimeoutException lockEx) {
            throw new LockContentionException("Account row lock contention during transfer " + req.transactionReference(), lockEx);
        }
    }

    private void auditSafely(DebitRequest req, String code, String detail) {
        try {
            auditService.recordRejectedDebit(
                    req.transactionReference(), req.accountId(), req.amount(), req.currency(), code, detail);
        } catch (Exception auditEx) {
            log.warn("Non-fatal failure recording rejected debit audit for ref={}: {}",
                    req.transactionReference(), auditEx.getMessage());
        }
    }
}
