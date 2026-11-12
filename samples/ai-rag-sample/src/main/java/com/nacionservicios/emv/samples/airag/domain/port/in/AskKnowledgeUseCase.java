package com.nacionservicios.emv.samples.airag.domain.port.in;

import com.nacionservicios.emv.samples.airag.domain.model.KnowledgeAnswer;

public interface AskKnowledgeUseCase {

    KnowledgeAnswer ask(String question);
}
