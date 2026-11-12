package com.nacionservicios.emv.samples.airag.infrastructure.persistence;

import com.nacionservicios.emv.samples.airag.domain.model.SampleItem;
import com.nacionservicios.emv.samples.airag.domain.port.out.SampleItemRepository;
import org.springframework.stereotype.Repository;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Adaptador de ejemplo -- reemplazar por la implementación real (JPA, Mongo,
 * BigQuery) usando el starter de datos elegido en la entrevista de
 * platform-architect. Este adaptador NO persiste entre reinicios.
 */
@Repository
public class InMemorySampleItemRepository implements SampleItemRepository {

    private final Map<String, SampleItem> store = new ConcurrentHashMap<>();

    @Override
    public SampleItem save(SampleItem item) {
        store.put(item.id(), item);
        return item;
    }

    @Override
    public Optional<SampleItem> findById(String id) {
        return Optional.ofNullable(store.get(id));
    }
}
