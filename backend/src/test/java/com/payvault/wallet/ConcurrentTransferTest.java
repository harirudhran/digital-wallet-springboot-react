package com.payvault.wallet;

import static org.assertj.core.api.Assertions.assertThat;

import com.payvault.wallet.dto.DepositRequest;
import com.payvault.wallet.dto.RegisterRequest;
import com.payvault.wallet.dto.TransferRequest;
import com.payvault.wallet.exception.InsufficientBalanceException;
import com.payvault.wallet.service.AuthService;
import com.payvault.wallet.service.WalletService;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest   // not @Transactional: threads need committed data
class ConcurrentTransferTest {

    private static final String DOMAIN = "@concurrency.test";

    @Autowired AuthService authService;
    @Autowired WalletService walletService;
    @Autowired JdbcTemplate jdbcTemplate;

    @DynamicPropertySource
    static void jwtProperties(DynamicPropertyRegistry registry) {
        registry.add("app.jwt.secret", () -> Base64.getEncoder().encodeToString(
                "0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8)));
    }

    @BeforeEach
    @AfterEach
    void cleanUp() {
        String pattern = "%" + DOMAIN;
        jdbcTemplate.update("""
                delete t from wallet_transactions t
                join wallets w on w.id = t.from_wallet_id or w.id = t.to_wallet_id
                join users u on u.id = w.user_id
                where u.email like ?""", pattern);
        jdbcTemplate.update("""
                delete w from wallets w
                join users u on u.id = w.user_id
                where u.email like ?""", pattern);
        jdbcTemplate.update("delete from users where email like ?", pattern);
    }

    @Test
    void tenOfTwentyConcurrentTransfersSucceedAndBalanceNeverGoesNegative() throws Exception {
        String sender = newUser("sender");
        String receiver = newUser("receiver");
        walletService.deposit(sender, new DepositRequest(new BigDecimal("1000.00")));

        List<Callable<Void>> tasks = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            tasks.add(() -> {
                walletService.transfer(sender, new TransferRequest(receiver, new BigDecimal("100.00")));
                return null;
            });
        }

        List<Throwable> failures = runConcurrently(tasks);

        // 1000.00 allows exactly ten transfers of 100.00; the other ten must be refused
        assertThat(failures).hasSize(10)
                .allMatch(t -> t instanceof InsufficientBalanceException);
        assertThat(balanceOf(sender)).isEqualByComparingTo("0.00");
        assertThat(balanceOf(receiver)).isEqualByComparingTo("1000.00");
        // 1 deposit + 10 successful transfers; failed ones left no trace
        assertThat(walletService.getTransactions(sender, 0, 50).totalElements()).isEqualTo(11);
        assertThat(walletService.getTransactions(receiver, 0, 50).totalElements()).isEqualTo(10);
    }

    @Test
    void transfersInOppositeDirectionsDoNotDeadlock() throws Exception {
        String a = newUser("a");
        String b = newUser("b");
        walletService.deposit(a, new DepositRequest(new BigDecimal("500.00")));
        walletService.deposit(b, new DepositRequest(new BigDecimal("500.00")));

        List<Callable<Void>> tasks = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            boolean aToB = i % 2 == 0;
            tasks.add(() -> {
                if (aToB) {
                    walletService.transfer(a, new TransferRequest(b, new BigDecimal("10.00")));
                } else {
                    walletService.transfer(b, new TransferRequest(a, new BigDecimal("10.00")));
                }
                return null;
            });
        }

        List<Throwable> failures = runConcurrently(tasks);

        assertThat(failures).isEmpty();                              // no deadlock, no lock errors
        assertThat(balanceOf(a)).isEqualByComparingTo("500.00");     // equal flows cancel out
        assertThat(balanceOf(b)).isEqualByComparingTo("500.00");
    }

    // ---------- helpers ----------

    private String newUser(String prefix) {
        String email = prefix + "-" + UUID.randomUUID() + DOMAIN;
        authService.register(new RegisterRequest("Concurrency " + prefix, email, "password123"));
        return email;
    }

    private BigDecimal balanceOf(String email) {
        return walletService.getWallet(email).balance();
    }

    /** Starts all tasks at the same moment and returns the exceptions they threw. */
    private List<Throwable> runConcurrently(List<Callable<Void>> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        CountDownLatch ready = new CountDownLatch(tasks.size());
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Throwable>> futures = new ArrayList<>();

        for (Callable<Void> task : tasks) {
            Callable<Throwable> job = () -> {
                ready.countDown();
                start.await();                 // everyone waits for the starting gun
                try {
                    task.call();
                    return null;
                } catch (Throwable t) {
                    return t;
                }
            };
            futures.add(pool.submit(job));
        }

        ready.await();
        start.countDown();

        List<Throwable> failures = new ArrayList<>();
        for (Future<Throwable> future : futures) {
            Throwable t = future.get(60, TimeUnit.SECONDS);
            if (t != null) {
                failures.add(t);
            }
        }
        pool.shutdown();
        return failures;
    }
}