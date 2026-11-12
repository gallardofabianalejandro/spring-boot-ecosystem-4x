package com.nacionservicios.emv.rag.ingest;

import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionOperations;

public class JdbcIngestionStateStore implements IngestionStateStore {

    private final JdbcTemplate jdbc;
    private final TransactionOperations tx;

    public JdbcIngestionStateStore(JdbcTemplate jdbc) {
        this(jdbc, TransactionOperations.withoutTransaction());
    }

    /** Con hikari auto-commit=false, sin transaccion el estado no se persiste y el re-run reingesta todo. */
    public JdbcIngestionStateStore(JdbcTemplate jdbc, TransactionOperations tx) {
        this.jdbc = jdbc;
        this.tx = tx;
    }

    @Override
    public Optional<IngestionState> find(String source) {
        return jdbc
                .query(
                        "SELECT source, content_hash, chunk_count, status FROM rag_ingestion WHERE source = ?",
                        (rs, i) -> new IngestionState(
                                rs.getString("source"),
                                rs.getString("content_hash"),
                                rs.getInt("chunk_count"),
                                IngestionState.Status.valueOf(rs.getString("status"))),
                        source)
                .stream()
                .findFirst();
    }

    @Override
    public void markPending(String source, String contentHash) {
        upsert(source, contentHash, 0, IngestionState.Status.PENDING);
    }

    @Override
    public void markDone(String source, String contentHash, int chunkCount) {
        upsert(source, contentHash, chunkCount, IngestionState.Status.DONE);
    }

    private void upsert(String source, String hash, int count, IngestionState.Status status) {
        tx.executeWithoutResult(s -> jdbc.update(
                """
                INSERT INTO rag_ingestion (source, content_hash, chunk_count, status, updated_at)
                VALUES (?, ?, ?, ?, now())
                ON CONFLICT (source) DO UPDATE
                SET content_hash = EXCLUDED.content_hash, chunk_count = EXCLUDED.chunk_count,
                    status = EXCLUDED.status, updated_at = now()
                """,
                source,
                hash,
                count,
                status.name()));
    }
}
