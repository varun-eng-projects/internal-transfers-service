package com.example.internaltransfers.transfers;

import com.example.internaltransfers.accounts.AccountService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
class TransferServiceMySqlConcurrencyTest {

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("payment_processing")
            .withUsername("et_user")
            .withPassword("et_password");

    @DynamicPropertySource
    static void registerDatasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");

        // Use Flyway migrations as the source of truth for schema creation.
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "none");
    }

    @Autowired
    private AccountService accountService;

    @Autowired
    private TransferService transferService;

    @Test
    void concurrentDebitsSerializeOnRowLocksInMySql() throws Exception {
        long sourceId = 93001;
        long destAId = 93002;
        long destBId = 93003;

        accountService.createAccount(sourceId, new BigDecimal("10.00000"));
        accountService.createAccount(destAId, new BigDecimal("0.00000"));
        accountService.createAccount(destBId, new BigDecimal("0.00000"));

        CountDownLatch startGate = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);

        try {
            Callable<Void> transferA = () -> {
                startGate.await();
                transferService.submitTransfer(sourceId, destAId, new BigDecimal("7.00000"), "mysql-concurrent-a");
                return null;
            };
            Callable<Void> transferB = () -> {
                startGate.await();
                transferService.submitTransfer(sourceId, destBId, new BigDecimal("7.00000"), "mysql-concurrent-b");
                return null;
            };

            Future<Void> f1 = pool.submit(transferA);
            Future<Void> f2 = pool.submit(transferB);
            startGate.countDown();

            int successes = 0;
            successes += completedSuccessfully(f1) ? 1 : 0;
            successes += completedSuccessfully(f2) ? 1 : 0;

            assertEquals(1, successes, "Exactly one transfer should succeed due to insufficient funds.");
            assertEquals("3.00000", accountService.getAccount(sourceId).getBalance().toPlainString());
        } finally {
            pool.shutdownNow();
            assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));
        }
    }

    private static boolean completedSuccessfully(Future<Void> future) throws InterruptedException {
        try {
            future.get(10, TimeUnit.SECONDS);
            return true;
        } catch (java.util.concurrent.TimeoutException ex) {
            throw new AssertionError("Timed out waiting for concurrent operation to complete.", ex);
        } catch (java.util.concurrent.ExecutionException ex) {
            return false;
        }
    }
}

