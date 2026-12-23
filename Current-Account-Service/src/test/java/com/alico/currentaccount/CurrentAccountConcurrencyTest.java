package com.alico.currentaccount;

import com.alico.currentaccount.dto.CurrentAccountDtos.*;
import com.alico.currentaccount.repository.AccountPostingRepository;
import com.alico.currentaccount.repository.CurrentAccountRepository;
import com.alico.currentaccount.repository.OutboxEventRepository;
import com.alico.currentaccount.service.CurrentAccountFacade;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class CurrentAccountConcurrencyTest extends AbstractPostgresTest {

    @Autowired
    private CurrentAccountFacade facade;
    @Autowired
    private CurrentAccountRepository accountRepo;
    @Autowired
    private AccountPostingRepository postingRepo;
    @Autowired
    private OutboxEventRepository outboxRepo;

    @BeforeEach
    void cleanDb() {
        outboxRepo.deleteAll();
        postingRepo.deleteAll();
        accountRepo.deleteAll();
    }

    @Test
    void concurrentDistinctDebitsAndIdenticalIdempotencyRacePreserveExactBalance() throws Exception {
        facade.createAccount(new CreateAccountRequest("ACC-HOT", "CIF-HOT", "USD", new BigDecimal("1000.00")));
        ExecutorService pool = Executors.newFixedThreadPool(10);
        try {
            // 20 distinct parallel debits of 25.00 USD -> exact 500.00 remaining
            List<Callable<AccountPostingResponse>> distinctTasks = new ArrayList<>();
            for (int i = 0; i < 20; i++) {
                final String ref = "CONC-" + i;
                distinctTasks.add(() -> facade.debit(new DebitRequest("ACC-HOT", ref, new BigDecimal("25.00"), "USD")));
            }
            List<Future<AccountPostingResponse>> results = pool.invokeAll(distinctTasks);
            for (Future<AccountPostingResponse> f : results) {
                f.get(15, TimeUnit.SECONDS);
            }
            assertThat(facade.getAccount("ACC-HOT").balance()).isEqualByComparingTo("500.00");
            assertThat(postingRepo.count()).isEqualTo(20L);

            // 10 parallel requests sharing ONE identical transactionReference -> single posting only
            CountDownLatch startGate = new CountDownLatch(1);
            List<Future<AccountPostingResponse>> raceFutures = new ArrayList<>();
            for (int i = 0; i < 10; i++) {
                raceFutures.add(pool.submit(() -> {
                    startGate.await(5, TimeUnit.SECONDS);
                    return facade.debit(new DebitRequest("ACC-HOT", "RACE-KEY-1", new BigDecimal("100.00"), "USD"));
                }));
            }
            startGate.countDown();
            for (Future<AccountPostingResponse> f : raceFutures) {
                assertThat(f.get(15, TimeUnit.SECONDS).amount()).isEqualByComparingTo("100.00");
            }
            assertThat(facade.getAccount("ACC-HOT").balance()).isEqualByComparingTo("400.00");
            assertThat(postingRepo.count()).isEqualTo(21L);
        } finally {
            pool.shutdownNow();
        }
    }
}
