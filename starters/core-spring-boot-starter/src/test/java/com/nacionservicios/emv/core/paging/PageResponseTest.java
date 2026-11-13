package com.nacionservicios.emv.core.paging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;

class PageResponseTest {

    @Test
    void of_whenMiddlePage_thenMetadataIsComputed() {
        var page = PageResponse.of(List.of("a", "b"), 1, 2, 7);

        assertThat(page.content()).containsExactly("a", "b");
        assertThat(page.page()).isEqualTo(1);
        assertThat(page.size()).isEqualTo(2);
        assertThat(page.totalElements()).isEqualTo(7);
        assertThat(page.totalPages()).isEqualTo(4);
        assertThat(page.first()).isFalse();
        assertThat(page.last()).isFalse();
    }

    @Test
    void of_whenFirstAndLastPage_thenFlagsAreSet() {
        var only = PageResponse.of(List.of("a"), 0, 10, 1);

        assertThat(only.first()).isTrue();
        assertThat(only.last()).isTrue();
        assertThat(only.totalPages()).isEqualTo(1);
    }

    @Test
    void of_whenEmpty_thenZeroPagesAndBothFlags() {
        var empty = PageResponse.<String>of(List.of(), 0, 10, 0);

        assertThat(empty.totalPages()).isZero();
        assertThat(empty.first()).isTrue();
        assertThat(empty.last()).isTrue();
    }

    @Test
    void of_whenInvalidSizeOrPage_thenThrows() {
        assertThatThrownBy(() -> PageResponse.of(List.of(), 0, 0, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> PageResponse.of(List.of(), -1, 10, 0)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void map_whenConverted_thenKeepsMetadata() {
        var mapped = PageResponse.of(List.of(1, 2), 0, 2, 5).map(n -> "n" + n);

        assertThat(mapped.content()).containsExactly("n1", "n2");
        assertThat(mapped.totalElements()).isEqualTo(5);
        assertThat(mapped.totalPages()).isEqualTo(3);
    }

    @Test
    void content_whenSourceListMutates_thenResponseIsUnaffected() {
        var source = new java.util.ArrayList<>(List.of("a"));
        var page = PageResponse.of(source, 0, 10, 1);

        source.add("b");

        assertThat(page.content()).containsExactly("a");
    }
}
