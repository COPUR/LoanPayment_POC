package com.alico.currentaccount;

import com.alico.currentaccount.domain.AccountStatus;
import com.alico.currentaccount.domain.CurrentAccount;
import com.alico.currentaccount.dto.CurrentAccountDtos.CreateAccountRequest;
import com.alico.currentaccount.dto.CurrentAccountDtos.CreditRequest;
import com.alico.currentaccount.exception.AccountInactiveException;
import com.alico.currentaccount.exception.LockContentionException;
import com.alico.currentaccount.repository.CurrentAccountRepository;
import com.alico.currentaccount.service.CurrentAccountFacade;
import com.alico.currentaccount.service.CurrentAccountTransactionalService;
import com.alico.currentaccount.service.DebitAuditService;
import jakarta.persistence.LockTimeoutException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.CannotAcquireLockException;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@SpringBootTest
class Elms181CurrentAccountEdgeCoverageTest extends AbstractPostgresTest {

    @Autowired
    private CurrentAccountFacade facade;

    @Autowired
    private CurrentAccountRepository accountRepo;

    @Test
    void rejectsCreditToInactiveAccountAndMapsLockContention() throws Exception {
        facade.createAccount(new CreateAccountRequest("ACC-INACT-CR", "CIF-IC", "USD", BigDecimal.ZERO));
        CurrentAccount acct = accountRepo.findByAccountId("ACC-INACT-CR").orElseThrow();
        acct.setStatus(AccountStatus.SUSPENDED);
        accountRepo.save(acct);

        assertThatThrownBy(() -> facade.creditDisbursement(
                new CreditRequest("ACC-INACT-CR", "CR-INACT-1", new BigDecimal("100.00"), "USD")))
                .isInstanceOf(AccountInactiveException.class);

        CurrentAccountTransactionalService txMock = mock(CurrentAccountTransactionalService.class);
        when(txMock.creditDisbursementTransactional(any()))
                .thenThrow(new CannotAcquireLockException("timeout", new LockTimeoutException("3000")));
        CurrentAccountFacade mockFacade = new CurrentAccountFacade(txMock, mock(DebitAuditService.class));
        assertThatThrownBy(() -> mockFacade.creditDisbursement(
                new CreditRequest("ACC-INACT-CR", "CR-LOCK-1", BigDecimal.TEN, "USD")))
                .isInstanceOf(LockContentionException.class);
    }
}
