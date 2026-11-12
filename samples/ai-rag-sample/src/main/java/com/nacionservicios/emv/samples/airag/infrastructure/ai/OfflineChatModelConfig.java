package com.nacionservicios.emv.samples.airag.infrastructure.ai;

import java.util.List;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/** Perfil offline: modelo de chat falso para probar el flujo RAG sin cuenta, sin red y sin costo. */
@Configuration(proxyBeanMethods = false)
@Profile("offline")
class OfflineChatModelConfig {

    @Bean
    ChatModel offlineChatModel() {
        return new ChatModel() {
            @Override
            public ChatResponse call(Prompt prompt) {
                String text = prompt.getContents();
                int start = text.indexOf("CONTEXTO:");
                int end = text.indexOf("PREGUNTA:");
                String context = start >= 0 && end > start ? text.substring(start + 9, end).strip() : text;
                String reply = "[modelo offline] Segun el contexto recuperado: " + context;
                return new ChatResponse(List.of(new Generation(AssistantMessage.builder().content(reply).build())));
            }
        };
    }
}
