package com.dodo;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Runs against a real PostgreSQL in a container, shared by all tests. Every test starts empty. */
@SpringBootTest
public abstract class PostgresTest {

    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    static {
        POSTGRES.start();
    }

    @Autowired
    protected JdbcTemplate jdbc;

    @BeforeEach
    void emptyTheDatabase() {
        jdbc.execute("TRUNCATE user_account, parking_lot CASCADE");
        jdbc.execute("TRUNCATE vehicle, debt, recognition_event CASCADE");
    }
}
