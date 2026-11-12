package com.nacionservicios.emv.samples.airag.domain.model;

import java.util.List;

public record KnowledgeAnswer(String text, List<String> sources, boolean answered) {}
