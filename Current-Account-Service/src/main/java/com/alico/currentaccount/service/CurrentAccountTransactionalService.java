package com.alico.currentaccount.service;

import com.alico.currentaccount.domain.*;
import com.alico.currentaccount.dto.CurrentAccountDtos.*;
import com.alico.currentaccount.exception.*;
import com.alico.currentaccount.repository.AccountPostingRepository;
import com.alico.currentaccount.repository.CurrentAccountRepository;
import com.alico.currentaccount.repository.OutboxEventRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class CurrentAccountTransactionalService {

    private final CurrentAccountRepository accountRepo;
    private final AccountPostingRepository postingRepo;
    private final OutboxEventRepository outboxRepo;
    private final ObjectMapper objectMapper;

    public CurrentAccountTransactionalService(
            CurrentAccountRepository accountRepo,
            AccountPostingRepository postingRepo,
            OutboxEventRepository outboxRepo,
            ObjectMapper objectMapper) {
        this.accountRepo = accountRepo;
        this.postingRepo = postingRepo;
        this.outboxRepo = outboxRepo;
        this.objectMapper = objectMapper;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED, rollbackFor = InvalidPostingRequestException.class)
    public AccountResponse createAccount(CreateAccountRequest req) throws InvalidPostingRequestException {
        BigDecimal validatedBalance = validateNonNegativeMoney(req.initialBalance());
        String currency = validateCurrency(req.currency());
        if (accountRepo.findByAccountId(req.accountId().trim()).isPresent()) {
            throw new IdempotencyConflictException("Account already exists: " + req.accountId());
        }
        CurrentAccount account = new CurrentAccount();
        account.setAccountId(req.accountId().trim());
        account.setCustomerId(req.customerId().trim());
        account.setCurrency(currency);
        account.setBalance(validatedBalance);
        account.setStatus(AccountStatus.ACTIVE);
        CurrentAccount saved = accountRepo.save(account);
        return toAccountResponse(saved);
    }

    @Transactional(readOnly = true)
    public AccountResponse getAccount(String accountId) {
        CurrentAccount account = accountRepo.findByAccountId(accountId)
                .orElseThrow(() -> new AccountNotFoundException("Account not found: " + accountId));
        return toAccountResponse(account);
    }

    @Transactional(
            isolation = Isolation.READ_COMMITTED,
            rollbackFor = {
                    InsufficientFundsException.class,
                    AccountInactiveException.class,
                    InvalidPostingRequestException.class
            }
    )
    public AccountPostingResponse debitTransactional(DebitRequest req)
            throws InsufficientFundsException, AccountInactiveException, InvalidPostingRequestException {
        String ref = requireNonBlank(req.transactionReference(), "transactionReference");
        String accountId = requireNonBlank(req.accountId(), "accountId");
        BigDecimal amount = validatePositiveMoney(req.amount());
        String currency = validateCurrency(req.currency());
        String fingerprint = fingerprint(accountId, PostingDirection.DEBIT, amount, currency);

        Optional<AccountPosting> existingOpt = postingRepo.findByTransactionReference(ref);
        if (existingOpt.isPresent()) {
            return verifyReplay(existingOpt.get(), fingerprint);
        }

        CurrentAccount account = accountRepo.findByAccountIdForUpdate(accountId)
                .orElseThrow(() -> new AccountNotFoundException("Account not found: " + accountId));

        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new AccountInactiveException("Account is not ACTIVE: " + accountId + " (" + account.getStatus() + ")");
        }
        if (!account.getCurrency().equals(currency)) {
            throw new InvalidPostingRequestException(
                    "Currency mismatch: request=" + currency + ", account=" + account.getCurrency());
        }
        if (account.getBalance().compareTo(amount) < 0) {
            throw new InsufficientFundsException(
                    "Insufficient funds on account " + accountId + ": balance=" + account.getBalance() + ", requested=" + amount);
        }

        BigDecimal updatedBalance = account.getBalance().subtract(amount).setScale(2, RoundingMode.UNNECESSARY);
        account.setBalance(updatedBalance);
        accountRepo.save(account);

        AccountPosting posting = savePosting(ref, accountId, PostingDirection.DEBIT, amount, currency, updatedBalance, fingerprint);
        saveOutboxEvent(ref, "CURRENT_ACCOUNT", accountId, "CurrentAccountDebited", amount, currency, updatedBalance);

        return toPostingResponse(posting, false);
    }

    @Transactional(
            isolation = Isolation.READ_COMMITTED,
            rollbackFor = {AccountInactiveException.class, InvalidPostingRequestException.class}
    )
    public AccountPostingResponse creditDisbursementTransactional(CreditRequest req)
            throws AccountInactiveException, InvalidPostingRequestException {
        String ref = requireNonBlank(req.transactionReference(), "transactionReference");
        String accountId = requireNonBlank(req.accountId(), "accountId");
        BigDecimal amount = validatePositiveMoney(req.amount());
        String currency = validateCurrency(req.currency());
        String fingerprint = fingerprint(accountId, PostingDirection.CREDIT_DISBURSEMENT, amount, currency);

        Optional<AccountPosting> existingOpt = postingRepo.findByTransactionReference(ref);
        if (existingOpt.isPresent()) {
            return verifyReplay(existingOpt.get(), fingerprint);
        }

        CurrentAccount account = accountRepo.findByAccountIdForUpdate(accountId)
                .orElseThrow(() -> new AccountNotFoundException("Account not found: " + accountId));

        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new AccountInactiveException("Account is not ACTIVE: " + accountId + " (" + account.getStatus() + ")");
        }
        if (!account.getCurrency().equals(currency)) {
            throw new InvalidPostingRequestException(
                    "Currency mismatch: request=" + currency + ", account=" + account.getCurrency());
        }

        BigDecimal updatedBalance = account.getBalance().add(amount).setScale(2, RoundingMode.UNNECESSARY);
        account.setBalance(updatedBalance);
        accountRepo.save(account);

        AccountPosting posting = savePosting(
                ref, accountId, PostingDirection.CREDIT_DISBURSEMENT, amount, currency, updatedBalance, fingerprint);
        saveOutboxEvent(ref, "CURRENT_ACCOUNT", accountId, "CurrentAccountCredited", amount, currency, updatedBalance);

        return toPostingResponse(posting, false);
    }

    @Transactional(
            isolation = Isolation.READ_COMMITTED,
            rollbackFor = {AccountInactiveException.class, InvalidPostingRequestException.class}
    )
    public AccountPostingResponse creditReversalTransactional(String originalTransactionReference)
            throws AccountInactiveException, InvalidPostingRequestException {
        String originalRef = requireNonBlank(originalTransactionReference, "originalTransactionReference");
        AccountPosting original = postingRepo.findByTransactionReference(originalRef)
                .orElseThrow(() -> new AccountNotFoundException("Original debit posting not found: " + originalRef));
        if (original.getDirection() != PostingDirection.DEBIT) {
            throw new InvalidPostingRequestException("Only DEBIT postings can be reversed: " + originalRef);
        }

        String reversalRef = originalRef + "-REV";
        String fingerprint = fingerprint(
                original.getAccountId(), PostingDirection.CREDIT_REVERSAL, original.getAmount(), original.getCurrency());

        Optional<AccountPosting> existingRev = postingRepo.findByTransactionReference(reversalRef);
        if (existingRev.isPresent()) {
            return verifyReplay(existingRev.get(), fingerprint);
        }

        CurrentAccount account = accountRepo.findByAccountIdForUpdate(original.getAccountId())
                .orElseThrow(() -> new AccountNotFoundException("Account not found: " + original.getAccountId()));
        if (account.getStatus() == AccountStatus.CLOSED) {
            throw new AccountInactiveException("Cannot reverse credit to CLOSED account: " + account.getAccountId());
        }

        BigDecimal updatedBalance = account.getBalance().add(original.getAmount()).setScale(2, RoundingMode.UNNECESSARY);
        account.setBalance(updatedBalance);
        accountRepo.save(account);

        AccountPosting reversal = savePosting(
                reversalRef, original.getAccountId(), PostingDirection.CREDIT_REVERSAL,
                original.getAmount(), original.getCurrency(), updatedBalance, fingerprint);
        saveOutboxEvent(reversalRef, "CURRENT_ACCOUNT", original.getAccountId(),
                "CurrentAccountCreditedReversal", original.getAmount(), original.getCurrency(), updatedBalance);

        return toPostingResponse(reversal, false);
    }

    @Transactional(
            isolation = Isolation.READ_COMMITTED,
            rollbackFor = {
                    InsufficientFundsException.class,
                    AccountInactiveException.class,
                    InvalidPostingRequestException.class
            }
    )
    public TransferResponse transferBetweenAccounts(TransferRequest req)
            throws InsufficientFundsException, AccountInactiveException, InvalidPostingRequestException {
        String fromId = requireNonBlank(req.fromAccountId(), "fromAccountId");
        String toId = requireNonBlank(req.toAccountId(), "toAccountId");
        if (fromId.equals(toId)) {
            throw new InvalidPostingRequestException("Source and destination accounts must differ");
        }
        String ref = requireNonBlank(req.transactionReference(), "transactionReference");
        BigDecimal amount = validatePositiveMoney(req.amount());
        String currency = validateCurrency(req.currency());

        // Lexicographic lock ordering prevents AB-BA deadlocks across concurrent reverse transfers
        List<String> lockOrder = fromId.compareTo(toId) <= 0 ? List.of(fromId, toId) : List.of(toId, fromId);
        Map<String, CurrentAccount> locked = new HashMap<>();
        for (String id : lockOrder) {
            CurrentAccount acct = accountRepo.findByAccountIdForUpdate(id)
                    .orElseThrow(() -> new AccountNotFoundException("Account not found: " + id));
            locked.put(id, acct);
        }

        CurrentAccount from = locked.get(fromId);
        CurrentAccount to = locked.get(toId);
        if (from.getStatus() != AccountStatus.ACTIVE || to.getStatus() != AccountStatus.ACTIVE) {
            throw new AccountInactiveException("Both transfer accounts must be ACTIVE");
        }
        if (!from.getCurrency().equals(currency) || !to.getCurrency().equals(currency)) {
            throw new InvalidPostingRequestException("Transfer currency mismatch");
        }
        if (from.getBalance().compareTo(amount) < 0) {
            throw new InsufficientFundsException("Insufficient funds for transfer from " + fromId);
        }

        BigDecimal fromAfter = from.getBalance().subtract(amount).setScale(2, RoundingMode.UNNECESSARY);
        BigDecimal toAfter = to.getBalance().add(amount).setScale(2, RoundingMode.UNNECESSARY);
        from.setBalance(fromAfter);
        to.setBalance(toAfter);
        accountRepo.save(from);
        accountRepo.save(to);

        String fp = fingerprint(fromId + "->" + toId, PostingDirection.DEBIT, amount, currency);
        savePosting(ref, fromId, PostingDirection.DEBIT, amount, currency, fromAfter, fp);
        saveOutboxEvent(ref, "CURRENT_ACCOUNT", fromId, "CurrentAccountDebited", amount, currency, fromAfter);

        return new TransferResponse(ref, lockOrder, fromAfter, toAfter);
    }

    @Transactional(readOnly = true)
    public AccountPostingResponse resolveReplay(String transactionReference, String accountId, PostingDirection dir,
                                                BigDecimal amount, String currency) throws InvalidPostingRequestException {
        BigDecimal normalized = validatePositiveMoney(amount);
        String ccy = validateCurrency(currency);
        AccountPosting existing = postingRepo.findByTransactionReference(transactionReference)
                .orElseThrow(() -> new IdempotencyConflictException("Concurrent posting conflict for " + transactionReference));
        String fp = fingerprint(accountId, dir, normalized, ccy);
        return verifyReplay(existing, fp);
    }

    @Transactional(readOnly = true)
    public AccountPostingResponse getPosting(String transactionReference) {
        AccountPosting posting = postingRepo.findByTransactionReference(transactionReference)
                .orElseThrow(() -> new AccountNotFoundException("Posting not found: " + transactionReference));
        return toPostingResponse(posting, false);
    }

    private AccountPosting savePosting(String ref, String accountId, PostingDirection dir,
                                       BigDecimal amount, String currency, BigDecimal balanceAfter, String fp) {
        AccountPosting posting = new AccountPosting();
        posting.setTransactionReference(ref);
        posting.setAccountId(accountId);
        posting.setDirection(dir);
        posting.setAmount(amount);
        posting.setCurrency(currency);
        posting.setBalanceAfter(balanceAfter);
        posting.setRequestFingerprint(fp);
        return postingRepo.save(posting);
    }

    private void saveOutboxEvent(String ref, String aggregateType, String aggregateId, String eventType,
                                 BigDecimal amount, String currency, BigDecimal balanceAfter) {
        String eventId = UUID.randomUUID().toString();
        LocalDateTime now = LocalDateTime.now();
        OutboxEvent event = new OutboxEvent();
        event.setEventId(eventId);
        event.setTransactionReference(ref);
        event.setSchemaVersion("1.0");
        event.setAggregateType(aggregateType);
        event.setAggregateId(aggregateId);
        event.setEventType(eventType);
        event.setOccurredAt(now);
        event.setPublished(false);
        event.setPayloadJson(toJson(Map.of(
                "eventId", eventId,
                "schemaVersion", "1.0",
                "transactionReference", ref,
                "eventType", eventType,
                "accountId", aggregateId,
                "amount", amount,
                "currency", currency,
                "balanceAfter", balanceAfter,
                "occurredAt", now.toString()
        )));
        outboxRepo.save(event);
    }

    private AccountPostingResponse verifyReplay(AccountPosting existing, String expectedFingerprint) {
        if (!existing.getRequestFingerprint().equals(expectedFingerprint)) {
            throw new IdempotencyConflictException(
                    "Idempotency conflict: transactionReference " + existing.getTransactionReference() + " used with different payload");
        }
        return toPostingResponse(existing, true);
    }

    private static BigDecimal validatePositiveMoney(BigDecimal amount) throws InvalidPostingRequestException {
        if (amount == null || amount.signum() <= 0 || amount.scale() > 2) {
            throw new InvalidPostingRequestException("Amount must be > 0 with scale <= 2");
        }
        return amount.setScale(2, RoundingMode.UNNECESSARY);
    }

    private static BigDecimal validateNonNegativeMoney(BigDecimal amount) throws InvalidPostingRequestException {
        if (amount == null || amount.signum() < 0 || amount.scale() > 2) {
            throw new InvalidPostingRequestException("Initial balance must be >= 0 with scale <= 2");
        }
        return amount.setScale(2, RoundingMode.UNNECESSARY);
    }

    private static String validateCurrency(String currency) throws InvalidPostingRequestException {
        if (currency == null || currency.trim().length() != 3) {
            throw new InvalidPostingRequestException("Currency must be a 3-letter ISO code");
        }
        return currency.trim().toUpperCase(Locale.ROOT);
    }

    private static String requireNonBlank(String value, String field) throws InvalidPostingRequestException {
        if (value == null || value.isBlank()) {
            throw new InvalidPostingRequestException(field + " must not be blank");
        }
        return value.trim();
    }

    private static String fingerprint(String accountId, PostingDirection dir, BigDecimal amount, String currency) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            String raw = accountId + "|" + dir.name() + "|" + amount.toPlainString() + "|" + currency;
            return HexFormat.of().formatHex(md.digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private String toJson(Object payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize outbox payload", e);
        }
    }

    private static AccountResponse toAccountResponse(CurrentAccount a) {
        return new AccountResponse(a.getAccountId(), a.getCustomerId(), a.getCurrency(), a.getBalance(), a.getStatus(), a.getVersion());
    }

    private static AccountPostingResponse toPostingResponse(AccountPosting p, boolean replayed) {
        return new AccountPostingResponse(
                p.getTransactionReference(), p.getAccountId(), p.getDirection(),
                p.getAmount(), p.getCurrency(), p.getBalanceAfter(), replayed);
    }
}
