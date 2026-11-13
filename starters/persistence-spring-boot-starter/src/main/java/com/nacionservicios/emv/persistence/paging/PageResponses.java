package com.nacionservicios.emv.persistence.paging;

import com.nacionservicios.emv.core.paging.PageResponse;
import java.util.function.Function;
import org.springframework.data.domain.Page;

/** Convierte un {@link Page} de Spring Data en el {@link PageResponse} del core. */
public final class PageResponses {

    private PageResponses() {
    }

    public static <T> PageResponse<T> from(Page<T> page) {
        return new PageResponse<>(page.getContent(), page.getNumber(), page.getSize(), page.getTotalElements(),
                page.getTotalPages(), page.isFirst(), page.isLast());
    }

    public static <T, R> PageResponse<R> from(Page<T> page, Function<? super T, ? extends R> mapper) {
        return from(page).map(mapper);
    }
}
