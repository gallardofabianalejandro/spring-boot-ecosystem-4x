package com.nacionservicios.emv.vectorstore.port;

import java.util.Map;

public record SearchHit(String id, String content, Map<String, Object> metadata, double score) {}
