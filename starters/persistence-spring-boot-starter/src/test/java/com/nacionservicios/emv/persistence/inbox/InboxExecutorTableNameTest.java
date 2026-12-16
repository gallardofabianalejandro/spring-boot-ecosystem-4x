package com.nacionservicios.emv.persistence.inbox;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;

class InboxExecutorTableNameTest {

    private final JdbcTemplate jdbc = new JdbcTemplate();
    private final DataSourceTransactionManager tx = new DataSourceTransactionManager();

    @Test
    void constructor_whenTableHasSchema_thenAccepted() {
        assertThatCode(() -> new InboxExecutor(jdbc, tx, "cart.inbox")).doesNotThrowAnyException();
    }

    @Test
    void constructor_whenTableNameIsNotAnIdentifier_thenRejected() {
        assertThatThrownBy(() -> new InboxExecutor(jdbc, tx, "inbox; DROP TABLE x"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
