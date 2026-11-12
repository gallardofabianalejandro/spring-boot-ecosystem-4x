package com.nacionservicios.emv.ai.gateway;

/** Puerto de acceso a un modelo de lenguaje; la capa application no depende de Spring AI. */
public interface AiGateway {

    AiResponse ask(String systemPrompt, String userPrompt);

    default AiResponse ask(String userPrompt) {
        return ask(null, userPrompt);
    }
}
