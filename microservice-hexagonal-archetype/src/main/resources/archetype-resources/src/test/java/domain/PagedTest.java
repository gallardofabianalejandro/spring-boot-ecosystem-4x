package ${package}.domain;

import static org.assertj.core.api.Assertions.assertThat;

import ${package}.domain.model.Paged;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class PagedTest {

    @Test
    void constructor_whenContentIsMutated_thenPageKeepsItsCopy() {
        var source = new ArrayList<>(List.of("a", "b"));
        var page = new Paged<>(source, 0, 20, 2);

        source.add("c");

        assertThat(page.content()).containsExactly("a", "b");
    }

    @Test
    void map_whenMapperGiven_thenKeepsPaginationAndConvertsContent() {
        var page = new Paged<>(List.of(1, 2), 3, 2, 8).map(n -> "n" + n);

        assertThat(page.content()).containsExactly("n1", "n2");
        assertThat(page.page()).isEqualTo(3);
        assertThat(page.size()).isEqualTo(2);
        assertThat(page.totalElements()).isEqualTo(8);
    }
}
