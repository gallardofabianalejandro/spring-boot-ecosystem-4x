package com.nacionservicios.emv.samples.airag.application.usecase;

import com.nacionservicios.emv.rag.query.RagService;
import com.nacionservicios.emv.samples.airag.domain.model.KnowledgeAnswer;
import com.nacionservicios.emv.samples.airag.domain.port.in.AskKnowledgeUseCase;
import org.springframework.stereotype.Service;

@Service
public class AskKnowledgeUseCaseImpl implements AskKnowledgeUseCase {

    private final RagService rag;

    public AskKnowledgeUseCaseImpl(RagService rag) {
        this.rag = rag;
    }

    @Override
    public KnowledgeAnswer ask(String question) {
        var answer = rag.ask(question);
        return new KnowledgeAnswer(answer.text(), answer.sources(), answer.answered());
    }
}
