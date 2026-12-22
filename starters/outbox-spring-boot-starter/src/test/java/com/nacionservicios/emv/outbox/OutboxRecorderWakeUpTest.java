package com.nacionservicios.emv.outbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.sql.Connection;
import java.time.Clock;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

class OutboxRecorderWakeUpTest {

    private final AtomicInteger wakeUps = new AtomicInteger();
    private OutboxRecorder recorder;
    private TransactionTemplate tx;

    @BeforeEach
    void setUp() throws Exception {
        var dataSource = mock(DataSource.class);
        when(dataSource.getConnection()).thenReturn(mock(Connection.class));
        tx = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
        recorder = new OutboxRecorder(mock(JdbcTemplate.class), "outbox_events", () -> null, Clock.systemUTC(),
                wakeUps::incrementAndGet);
    }

    private static OutboxMessage message() {
        return OutboxMessage.of("orders", "1", "OrderCreated", "{}");
    }

    @Test
    void record_whenTransactionCommits_thenWakesTheRelayOnce() {
        tx.executeWithoutResult(status -> {
            recorder.record(message());
            recorder.record(message());
            assertThat(wakeUps).hasValue(0);
        });

        assertThat(wakeUps).hasValue(1);
    }

    @Test
    void record_whenTransactionRollsBack_thenDoesNotWakeTheRelay() {
        tx.executeWithoutResult(status -> {
            recorder.record(message());
            status.setRollbackOnly();
        });

        assertThat(wakeUps).hasValue(0);
    }
}
