package com.nacionservicios.emv.core.readmodel;

import com.nacionservicios.emv.core.paging.PageResponse;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Puerto de lectura de un read model (vista denormalizada alimentada por eventos). La escritura es solo
 * {@link #upsertIfNewer}: con una version por entidad, un evento repetido o fuera de orden no pisa un estado mas nuevo.
 */
public interface ReadModelRepository<T> {

    Optional<T> findById(String id);

    /** Varios por id en una consulta (evita el N+1 de pedir de a uno); los inexistentes se omiten. */
    List<T> findByIds(Collection<String> ids);

    PageResponse<T> findPage(int page, int size);

    /** Aplica el documento solo si {@code version} es mayor a la guardada; devuelve false si se ignoro. */
    boolean upsertIfNewer(String id, long version, T document);

    void delete(String id);
}
