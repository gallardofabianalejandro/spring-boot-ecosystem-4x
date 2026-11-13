package com.nacionservicios.emv.core.paging;

import java.util.List;
import java.util.function.Function;

/**
 * Pagina de resultados con metadatos, lista para devolver en una API REST. {@code page} arranca en 0.
 * No depende de Spring Data: se arma con {@link #of} desde cualquier fuente.
 */
public record PageResponse<T>(
        List<T> content, int page, int size, long totalElements, int totalPages, boolean first, boolean last) {

    public PageResponse {
        content = List.copyOf(content);
    }

    public static <T> PageResponse<T> of(List<T> content, int page, int size, long totalElements) {
        if (size < 1) {
            throw new IllegalArgumentException("size debe ser >= 1");
        }
        if (page < 0) {
            throw new IllegalArgumentException("page debe ser >= 0");
        }
        int totalPages = (int) ((totalElements + size - 1) / size);
        return new PageResponse<>(content, page, size, totalElements, totalPages, page == 0, page >= totalPages - 1);
    }

    public <R> PageResponse<R> map(Function<? super T, ? extends R> mapper) {
        return new PageResponse<>(
                content.stream().<R>map(mapper).toList(), page, size, totalElements, totalPages, first, last);
    }
}
