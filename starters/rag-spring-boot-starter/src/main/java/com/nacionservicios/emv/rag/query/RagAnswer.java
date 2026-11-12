package com.nacionservicios.emv.rag.query;

import java.util.List;

public record RagAnswer(String text, List<String> sources, boolean answered) {}
