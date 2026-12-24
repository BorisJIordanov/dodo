package com.dodo.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.dodo.PostgresTest;
import com.dodo.vehicle.UserAccountRepository;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class FirstAdministratorTest extends PostgresTest {

    @Autowired
    private UserAccountRepository users;
    @Autowired
    private AccountService accounts;

    @Test
    void copiesThatStartTogetherCreateOneAdministrator() throws Exception {
        SecurityProperties properties = new SecurityProperties("x".repeat(32), Duration.ofHours(8),
                "admin@example.com", "correct horse battery");
        FirstAdministrator first = new FirstAdministrator(users, accounts, properties);
        CyclicBarrier together = new CyclicBarrier(3);
        Callable<Void> start = () -> {
            together.await();
            first.run(null);
            return null;
        };
        try (ExecutorService copies = Executors.newFixedThreadPool(3)) {
            for (Future<Void> copy : copies.invokeAll(List.of(start, start, start))) {
                copy.get();
            }
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM user_account WHERE role = 'ADMIN'", Integer.class))
                .isOne();
    }
}
