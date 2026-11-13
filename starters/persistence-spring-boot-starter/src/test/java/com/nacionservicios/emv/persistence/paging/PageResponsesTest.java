package com.nacionservicios.emv.persistence.paging;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

class PageResponsesTest {

    @Test
    void from_whenSpringPage_thenCopiesContentAndMetadata() {
        var springPage = new PageImpl<>(List.of("a", "b"), PageRequest.of(1, 2), 5);

        var response = PageResponses.from(springPage);

        assertThat(response.content()).containsExactly("a", "b");
        assertThat(response.page()).isEqualTo(1);
        assertThat(response.size()).isEqualTo(2);
        assertThat(response.totalElements()).isEqualTo(5);
        assertThat(response.totalPages()).isEqualTo(3);
        assertThat(response.first()).isFalse();
        assertThat(response.last()).isFalse();
    }

    @Test
    void from_whenLastPage_thenLastFlagIsSet() {
        var response = PageResponses.from(new PageImpl<>(List.of("e"), PageRequest.of(2, 2), 5));

        assertThat(response.last()).isTrue();
    }

    @Test
    void from_whenMapperGiven_thenConvertsContent() {
        var response = PageResponses.from(new PageImpl<>(List.of(1, 2), PageRequest.of(0, 2), 2), n -> "n" + n);

        assertThat(response.content()).containsExactly("n1", "n2");
    }
}
