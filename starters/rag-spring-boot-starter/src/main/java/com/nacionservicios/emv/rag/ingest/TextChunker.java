package com.nacionservicios.emv.rag.ingest;

import java.util.ArrayList;
import java.util.List;

/** Chunking determinista: junta parrafos hasta {@code size} y corta por caracteres con solapamiento si un parrafo no entra. */
public class TextChunker {

    private final int size;
    private final int overlap;

    public TextChunker(int size, int overlap) {
        if (size <= 0 || overlap < 0 || overlap >= size) {
            throw new IllegalArgumentException("chunk-size debe ser > 0 y chunk-overlap menor que chunk-size");
        }
        this.size = size;
        this.overlap = overlap;
    }

    public List<String> split(String text) {
        List<String> chunks = new ArrayList<>();
        if (text == null || text.isBlank()) {
            return chunks;
        }
        StringBuilder current = new StringBuilder();
        for (String paragraph : text.strip().split("\\n\\s*\\n")) {
            String p = paragraph.strip();
            if (p.isEmpty()) {
                continue;
            }
            if (p.length() > size) {
                flush(current, chunks);
                hardSplit(p, chunks);
            } else if (current.length() > 0 && current.length() + 2 + p.length() > size) {
                flush(current, chunks);
                current.append(p);
            } else {
                if (current.length() > 0) {
                    current.append("\n\n");
                }
                current.append(p);
            }
        }
        flush(current, chunks);
        return chunks;
    }

    private void hardSplit(String p, List<String> chunks) {
        int step = size - overlap;
        for (int start = 0; start < p.length(); start += step) {
            chunks.add(p.substring(start, Math.min(start + size, p.length())));
            if (start + size >= p.length()) {
                break;
            }
        }
    }

    private static void flush(StringBuilder current, List<String> chunks) {
        if (current.length() > 0) {
            chunks.add(current.toString());
            current.setLength(0);
        }
    }
}
