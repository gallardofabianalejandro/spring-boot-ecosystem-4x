package com.nacionservicios.emv.vectorstore.port;

import java.util.Map;

/** {@code id} debe ser un UUID determinista (tabla pgvector con id uuid). */
public record StoredChunk(String id, String content, Map<String, Object> metadata) {}
