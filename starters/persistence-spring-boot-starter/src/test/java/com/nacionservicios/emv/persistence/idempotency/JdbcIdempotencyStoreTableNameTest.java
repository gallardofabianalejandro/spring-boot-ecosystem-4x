package com.nacionservicios.emv.persistence.idempotency;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.jdbc.core.JdbcTemplate;

/** El nombre de la tabla es configurable (con schema opcional) y se valida porque se concatena en el SQL. */
class JdbcIdempotencyStoreTableNameTest {

    /** JdbcTemplate que solo recuerda el ultimo SQL: no hace falta base de datos para ver que se arma. */
    private static final class RecordingJdbc extends JdbcTemplate {
        String sql = "";

        @Override
        public int update(String sql, Object... args) {
            this.sql = sql;
            return 0;
        }
    }

    @Test
    void release_whenTableHasSchema_thenSqlIsQualified() {
        var jdbc = new RecordingJdbc();

        new JdbcIdempotencyStore(jdbc, "ordering.idempotency_keys").release("k1");

        assertThat(jdbc.sql).isEqualTo("DELETE FROM ordering.idempotency_keys WHERE key = ?");
    }

    @Test
    void tryAcquire_whenDefaultTable_thenUsesAliasInTheConflictWhere() {
        var jdbc = new RecordingJdbc();

        new JdbcIdempotencyStore(jdbc).tryAcquire("k1", Duration.ofMinutes(1));

        assertThat(jdbc.sql).contains("INSERT INTO idempotency_keys AS k").contains("WHERE k.status <> ?");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "keys; DROP TABLE x", "a.b.c", "1table", "tabla con espacio", "x-y"})
    void constructor_whenTableNameIsNotAnIdentifier_thenRejects(String name) {
        assertThatThrownBy(() -> new JdbcIdempotencyStore(new RecordingJdbc(), name))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
