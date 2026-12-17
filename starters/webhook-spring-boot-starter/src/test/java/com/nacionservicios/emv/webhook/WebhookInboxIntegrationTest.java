package com.nacionservicios.emv.webhook;

import static org.assertj.core.api.Assertions.assertThat;

import com.zaxxer.hikari.HikariDataSource;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@Testcontainers
class WebhookInboxIntegrationTest {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(DockerImageName.parse("postgres:16-alpine"));

    private static HikariDataSource dataSource;
    private JdbcTemplate jdbc;
    private WebhookInbox inbox;

    @BeforeAll
    static void schema() throws Exception {
        dataSource = new HikariDataSource();
        dataSource.setJdbcUrl(POSTGRES.getJdbcUrl());
        dataSource.setUsername(POSTGRES.getUsername());
        dataSource.setPassword(POSTGRES.getPassword());
        dataSource.setMaximumPoolSize(16);
        dataSource.setAutoCommit(false);
        var sql = new String(WebhookInboxIntegrationTest.class.getResourceAsStream("/db/webhook/webhook_tables.sql").readAllBytes());
        new TransactionTemplate(new DataSourceTransactionManager(dataSource)).executeWithoutResult(s -> new JdbcTemplate(dataSource).execute(sql));
    }

    @AfterAll
    static void close() {
        dataSource.close();
    }

    @BeforeEach
    void clean() {
        jdbc = new JdbcTemplate(dataSource);
        var tx = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
        tx.executeWithoutResult(s -> jdbc.execute("DELETE FROM webhook_events"));
        inbox = new WebhookInbox(jdbc, tx, Clock.fixed(Instant.parse("2026-12-17T12:00:00Z"), ZoneOffset.UTC));
    }

    @Test
    void accept_whenFirstDelivery_thenStoredAndWhenRepeated_thenDuplicateWithoutASecondRow() {
        assertThat(inbox.accept("pagos", "evt_1", "a".getBytes())).isEqualTo(WebhookInbox.Result.ACCEPTED);
        assertThat(inbox.accept("pagos", "evt_1", "a".getBytes())).isEqualTo(WebhookInbox.Result.DUPLICATE);

        assertThat(jdbc.queryForObject("SELECT count(*) FROM webhook_events", Integer.class)).isEqualTo(1);
    }

    @Test
    void accept_whenSameEventIdFromAnotherProvider_thenItIsADifferentEvent() {
        assertThat(inbox.accept("pagos", "evt_1", "a".getBytes())).isEqualTo(WebhookInbox.Result.ACCEPTED);
        assertThat(inbox.accept("envios", "evt_1", "a".getBytes())).isEqualTo(WebhookInbox.Result.ACCEPTED);
    }

    @Test
    void accept_whenPayloadHasOddBytes_thenItIsStoredExactly() {
        var raw = new byte[]{'{', ' ', ' ', (byte) 0xC3, (byte) 0x28, '\n', 0, '}'};

        inbox.accept("pagos", "evt_raw", raw);

        assertThat(inbox.pending(10)).singleElement().satisfies(e -> assertThat(e.payload()).isEqualTo(raw));
    }

    @Test
    void pending_whenProcessed_thenLeavesTheQueue() {
        inbox.accept("pagos", "evt_1", "a".getBytes());
        inbox.accept("pagos", "evt_2", "b".getBytes());
        var first = inbox.pending(10).getFirst();

        assertThat(inbox.markProcessed(first.id())).isTrue();
        assertThat(inbox.markProcessed(first.id())).as("ya procesado").isFalse();

        assertThat(inbox.pending(10)).hasSize(1).first().satisfies(e -> assertThat(e.eventId()).isNotEqualTo(first.eventId()));
    }

    @Test
    void accept_whenTheSameEventArrivesInParallel_thenExactlyOneIsAccepted() throws Exception {
        try (var pool = Executors.newFixedThreadPool(8)) {
            var tasks = IntStream.range(0, 8).<Callable<WebhookInbox.Result>>mapToObj(i -> () -> inbox.accept("pagos", "evt_race", "x".getBytes())).toList();
            var results = pool.invokeAll(tasks).stream().map(f -> {
                try {
                    return f.get();
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            }).toList();

            assertThat(results.stream().filter(r -> r == WebhookInbox.Result.ACCEPTED)).hasSize(1);
        }
    }
}
