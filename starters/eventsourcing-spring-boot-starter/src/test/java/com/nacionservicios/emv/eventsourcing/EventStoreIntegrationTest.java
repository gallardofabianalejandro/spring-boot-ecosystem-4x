package com.nacionservicios.emv.eventsourcing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.zaxxer.hikari.HikariDataSource;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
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
import tools.jackson.databind.json.JsonMapper;

@Testcontainers
class EventStoreIntegrationTest {

    // Agregado de ejemplo: el estado sale solo de aplicar los eventos en orden.
    record ItemAdded(String sku, int quantity) {
    }

    record OrderConfirmed(String by) {
    }

    record Order(int units, boolean confirmed) {
        Order apply(Object event) {
            return switch (event) {
                case ItemAdded added -> new Order(units + added.quantity(), confirmed);
                case OrderConfirmed ignored -> new Order(units, true);
                default -> throw new IllegalStateException("Evento desconocido: " + event);
            };
        }
    }

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(DockerImageName.parse("postgres:16-alpine"));

    private static HikariDataSource dataSource;
    private static TransactionTemplate tx;
    private static JdbcTemplate jdbc;

    private EventStore store;
    private String stream;

    @BeforeAll
    static void schema() throws Exception {
        dataSource = new HikariDataSource();
        dataSource.setJdbcUrl(POSTGRES.getJdbcUrl());
        dataSource.setUsername(POSTGRES.getUsername());
        dataSource.setPassword(POSTGRES.getPassword());
        // Como los servicios: sin auto-commit, asi una escritura sin transaccion se nota.
        dataSource.setAutoCommit(false);
        jdbc = new JdbcTemplate(dataSource);
        tx = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
        var sql = new String(EventStoreIntegrationTest.class
                .getResourceAsStream("/db/eventsourcing/event_store.sql").readAllBytes());
        tx.executeWithoutResult(s -> jdbc.execute(sql));
    }

    @AfterAll
    static void close() {
        dataSource.close();
    }

    @BeforeEach
    void setUp() {
        store = new EventStore(jdbc, tx, JsonMapper.builder().build(), Clock.systemUTC(), List.of(
                new EventType<>("order.item-added.v1", ItemAdded.class),
                new EventType<>("order.confirmed.v1", OrderConfirmed.class)));
        stream = "order-" + UUID.randomUUID();
    }

    private Rehydrated<Order> order() {
        return tx.execute(s -> store.rehydrate(stream, new Order(0, false), Order::apply));
    }

    @Test
    void rehydrate_whenEventsWereAppended_thenStateAndVersionComeFromThem() {
        assertThat(store.append(stream, 0, List.of(new ItemAdded("a", 2), new ItemAdded("b", 1)))).isEqualTo(2);
        assertThat(store.append(stream, 2, List.of(new OrderConfirmed("ana")))).isEqualTo(3);

        assertThat(order()).isEqualTo(new Rehydrated<>(new Order(3, true), 3));
    }

    @Test
    void rehydrate_whenTheStreamIsEmpty_thenVersionIsZero() {
        assertThat(order()).isEqualTo(new Rehydrated<>(new Order(0, false), 0));
    }

    @Test
    void append_whenTheExpectedVersionIsStale_thenNothingIsWritten() {
        store.append(stream, 0, List.of(new ItemAdded("a", 1)));

        assertThatThrownBy(() -> store.append(stream, 0, List.of(new ItemAdded("b", 1))))
                .isInstanceOf(ConcurrentAppendException.class);
        assertThatThrownBy(() -> store.append(stream, 5, List.of(new ItemAdded("b", 1))))
                .isInstanceOf(ConcurrentAppendException.class);
        assertThat(order().version()).isEqualTo(1);
    }

    @Test
    void append_whenWritersCompete_thenOnlyOneWins() throws Exception {
        int writers = 4;
        var barrier = new CyclicBarrier(writers);
        Callable<Boolean> write = () -> tx.execute(s -> {
            try {
                barrier.await();
                store.append(stream, 0, List.of(new ItemAdded("a", 1)));
                return true;
            } catch (ConcurrentAppendException e) {
                s.setRollbackOnly();
                return false;
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });

        try (var pool = Executors.newFixedThreadPool(writers)) {
            var results = pool.invokeAll(IntStream.range(0, writers).mapToObj(i -> write).toList());
            int winners = 0;
            for (var result : results) {
                winners += result.get() ? 1 : 0;
            }
            assertThat(winners).isEqualTo(1);
        }
        assertThat(order().version()).isEqualTo(1);
    }

    @Test
    void append_whenTheCallerTransactionRollsBack_thenNothingIsWritten() {
        tx.executeWithoutResult(s -> {
            store.append(stream, 0, List.of(new ItemAdded("a", 1)));
            s.setRollbackOnly();
        });

        assertThat(order().version()).isZero();
    }

    @Test
    void append_whenAnEventTypeIsNotRegistered_thenFails() {
        assertThatThrownBy(() -> store.append(stream, 0, List.of("texto suelto")))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("EventType");
    }

    @Test
    void readAll_whenResumedFromAPosition_thenReturnsLaterEventsInOrder() {
        long before = tx.execute(s -> jdbc.queryForObject("SELECT COALESCE(MAX(position), 0) FROM event_store", Long.class));
        store.append(stream, 0, List.of(new ItemAdded("a", 1), new ItemAdded("b", 2), new OrderConfirmed("ana")));

        var first = tx.execute(s -> store.readAll(before, 2));
        var rest = tx.execute(s -> store.readAll(first.getLast().position(), 2));

        assertThat(first).extracting(StoredEvent::version).containsExactly(1L, 2L);
        assertThat(rest).extracting(StoredEvent::data).containsExactly(new OrderConfirmed("ana"));
    }

    @Test
    void constructor_whenAnEventNameIsRepeated_thenFails() {
        assertThatThrownBy(() -> new EventStore(jdbc, tx, JsonMapper.builder().build(), Clock.systemUTC(), List.of(
                new EventType<>("x.v1", ItemAdded.class), new EventType<>("x.v1", OrderConfirmed.class))))
                .isInstanceOf(IllegalStateException.class);
    }
}
