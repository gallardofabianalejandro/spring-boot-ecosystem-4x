package ${package};

import static org.assertj.core.api.Assertions.assertThat;

import ${package}.domain.model.SampleItem;
import ${package}.infrastructure.persistence.InMemorySampleItemRepository;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class InMemorySampleItemRepositoryTest {

    private final InMemorySampleItemRepository repository = new InMemorySampleItemRepository();

    private static SampleItem item(String name) {
        return new SampleItem(UUID.randomUUID(), name, null, 1, BigDecimal.ONE);
    }

    @Test
    void saveAndFind_whenSaved_thenFoundByIdAndName() {
        var saved = repository.save(item("uno"));

        assertThat(repository.findById(saved.id())).contains(saved);
        assertThat(repository.findByName("uno")).contains(saved);
        assertThat(repository.findByName("otro")).isEmpty();
    }

    @Test
    void findAll_whenSeveralItems_thenSortedByNameAndPaged() {
        repository.save(item("c"));
        repository.save(item("a"));
        repository.save(item("b"));

        var first = repository.findAll(0, 2);
        var second = repository.findAll(1, 2);

        assertThat(first.content()).extracting(SampleItem::name).containsExactly("a", "b");
        assertThat(second.content()).extracting(SampleItem::name).containsExactly("c");
        assertThat(first.totalElements()).isEqualTo(3);
    }

    @Test
    void deleteById_whenExistsOrNot_thenReportsIt() {
        var saved = repository.save(item("uno"));

        assertThat(repository.deleteById(saved.id())).isTrue();
        assertThat(repository.deleteById(saved.id())).isFalse();
    }
}
