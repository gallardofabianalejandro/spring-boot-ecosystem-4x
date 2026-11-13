package ${package}.infrastructure.persistence;

import ${package}.domain.model.Paged;
import ${package}.domain.model.SampleItem;
import ${package}.domain.port.out.SampleItemRepository;
import java.util.Comparator;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Repository;

/**
 * Adaptador sin base de datos: NO persiste entre reinicios. Al elegir la capacidad persistence el molde lo reemplaza
 * por el adaptador JPA con PostgreSQL.
 */
@Repository
public class InMemorySampleItemRepository implements SampleItemRepository {

    private final Map<UUID, SampleItem> store = new ConcurrentHashMap<>();

    @Override
    public SampleItem save(SampleItem item) {
        store.put(item.id(), item);
        return item;
    }

    @Override
    public Optional<SampleItem> findById(UUID id) {
        return Optional.ofNullable(store.get(id));
    }

    @Override
    public Optional<SampleItem> findByName(String name) {
        return store.values().stream().filter(item -> item.name().equals(name)).findFirst();
    }

    @Override
    public Paged<SampleItem> findAll(int page, int size) {
        var sorted = store.values().stream().sorted(Comparator.comparing(SampleItem::name)).toList();
        var content = sorted.stream().skip((long) page * size).limit(size).toList();
        return new Paged<>(content, page, size, sorted.size());
    }

    @Override
    public boolean deleteById(UUID id) {
        return store.remove(id) != null;
    }
}
