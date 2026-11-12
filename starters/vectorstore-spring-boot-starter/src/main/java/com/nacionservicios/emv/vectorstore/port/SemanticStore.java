package com.nacionservicios.emv.vectorstore.port;

import java.util.List;

/** Puerto de busqueda semantica; la capa application no depende de Spring AI. */
public interface SemanticStore {

    /** Inserta o actualiza por id: reingestar los mismos chunks no duplica filas. */
    void upsert(List<StoredChunk> chunks);

    /** Resultados por similitud descendente, descartando los que no alcanzan el umbral (0..1). */
    List<SearchHit> search(String query, int topK, double similarityThreshold);

    /** Borra todos los chunks cuyo metadata {@code source} coincide. */
    void deleteBySource(String source);
}
