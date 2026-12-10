package ${package}.api.web;

import static org.assertj.core.api.Assertions.assertThat;

import ${package}.domain.model.Paged;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ModelTypeAssertionsTest {

    @Test
    void findDomainTypes_whenDomainObjectNestedInList_thenReported() {
        var page = new Paged<String>(List.of(), 0, 1, 0);

        assertThat(ModelTypeAssertions.findDomainTypes(Map.of("items", List.of(page)))).containsExactly(Paged.class.getName());
    }

    @Test
    void findDomainTypes_whenOnlyPlainValues_thenEmpty() {
        assertThat(ModelTypeAssertions.findDomainTypes(Map.of("items", List.of("a"), "page", 0))).isEmpty();
    }
}
