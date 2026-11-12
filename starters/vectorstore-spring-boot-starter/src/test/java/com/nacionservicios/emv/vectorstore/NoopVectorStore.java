package com.nacionservicios.emv.vectorstore;

import java.util.List;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter;

/** VectorStore vacio para tests de wiring. */
public class NoopVectorStore implements VectorStore {

    @Override
    public void add(List<Document> documents) {}

    @Override
    public void delete(List<String> idList) {}

    @Override
    public void delete(Filter.Expression filterExpression) {}

    @Override
    public List<Document> similaritySearch(SearchRequest request) {
        return List.of();
    }
}
