package com.nacionservicios.emv.rag.ingest;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class TextChunkerTest {

    @Test
    void split_whenShortText_thenSingleChunk() {
        assertThat(new TextChunker(100, 10).split("hola mundo")).containsExactly("hola mundo");
    }

    @Test
    void split_whenBlankOrNull_thenEmpty() {
        assertThat(new TextChunker(100, 10).split("   ")).isEmpty();
        assertThat(new TextChunker(100, 10).split(null)).isEmpty();
    }

    @Test
    void split_whenLongText_thenChunksRespectSizeAndOverlap() {
        String text = "a".repeat(250);
        List<String> chunks = new TextChunker(100, 20).split(text);

        assertThat(chunks).hasSize(3);
        assertThat(chunks).allMatch(c -> c.length() <= 100);
        assertThat(String.join("", chunks).length()).isGreaterThan(250);
    }

    @Test
    void split_whenParagraphs_thenPrefersParagraphBoundaries() {
        String text = "Primer parrafo corto.\n\nSegundo parrafo corto.\n\nTercer parrafo corto.";
        List<String> chunks = new TextChunker(40, 0).split(text);

        assertThat(chunks).hasSize(3);
        assertThat(chunks.getFirst()).isEqualTo("Primer parrafo corto.");
    }

    @Test
    void split_whenSameInputTwice_thenSameOutput() {
        String text = "x ".repeat(500);
        assertThat(new TextChunker(120, 30).split(text)).isEqualTo(new TextChunker(120, 30).split(text));
    }

    @Test
    void constructor_whenOverlapNotSmallerThanSize_thenRejected() {
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> new TextChunker(50, 50))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
