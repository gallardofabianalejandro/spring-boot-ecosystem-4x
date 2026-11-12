package com.nacionservicios.emv.vectorstore.autoconfigure;

import com.nacionservicios.emv.vectorstore.port.SearchHit;
import com.nacionservicios.emv.vectorstore.port.SemanticStore;
import com.nacionservicios.emv.vectorstore.port.StoredChunk;
import java.util.List;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.transaction.support.TransactionOperations;

public class SpringAiSemanticStore implements SemanticStore {

    static final String SOURCE = "source";

    private final VectorStore vectorStore;
    private final TransactionOperations tx;

    public SpringAiSemanticStore(VectorStore vectorStore) {
        this(vectorStore, TransactionOperations.withoutTransaction());
    }

    /**
     * Con hikari auto-commit=false (default del ecosistema) un JdbcTemplate fuera de una transaccion no persiste:
     * las escrituras van dentro de {@code tx}.
     */
    public SpringAiSemanticStore(VectorStore vectorStore, TransactionOperations tx) {
        this.vectorStore = vectorStore;
        this.tx = tx;
    }

    @Override
    public void upsert(List<StoredChunk> chunks) {
        if (chunks.isEmpty()) {
            return;
        }
        var documents = chunks.stream()
                .map(c -> new Document(c.id(), c.content(), c.metadata()))
                .toList();
        tx.executeWithoutResult(status -> vectorStore.add(documents));
    }

    @Override
    public List<SearchHit> search(String query, int topK, double similarityThreshold) {
        var request = SearchRequest.builder()
                .query(query)
                .topK(topK)
                .similarityThreshold(similarityThreshold)
                .build();
        return vectorStore.similaritySearch(request).stream()
                .map(d -> new SearchHit(d.getId(), d.getText(), d.getMetadata(), d.getScore() == null ? 0d : d.getScore()))
                .toList();
    }

    @Override
    public void deleteBySource(String source) {
        var filter = new FilterExpressionBuilder().eq(SOURCE, source).build();
        tx.executeWithoutResult(status -> vectorStore.delete(filter));
    }
}
