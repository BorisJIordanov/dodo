package com.dodo;

import com.dodo.common.AdjustableClock;
import com.dodo.payment.FakeGateway;
import com.dodo.session.CountingBarrier;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Runs against a real PostgreSQL in a container, shared by all tests. Every test starts empty. */
@SpringBootTest(properties = {
        "dodo.security.jwt-secret=only-for-tests-only-for-tests-only-for-tests",
        // Tests never call Claude, even on a computer that has a key.
        "dodo.chat.api-key="})
@Import({FakeGateway.class, CountingBarrier.class, PostgresTest.TimeForTests.class})
public abstract class PostgresTest {

    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    static {
        POSTGRES.start();
    }

    @Autowired
    protected JdbcTemplate jdbc;
    @Autowired
    protected FakeGateway gateway;
    @Autowired
    protected CountingBarrier barrier;
    @Autowired
    protected AdjustableClock clock;

    @BeforeEach
    void startEmpty() {
        jdbc.execute("TRUNCATE user_account, parking_lot CASCADE");
        jdbc.execute("TRUNCATE vehicle, debt, recognition_event CASCADE");
        gateway.reset();
        barrier.reset();
        clock.reset();
    }

    @TestConfiguration
    static class TimeForTests {

        @Bean
        @Primary
        AdjustableClock adjustableClock() {
            return new AdjustableClock();
        }
    }
}
