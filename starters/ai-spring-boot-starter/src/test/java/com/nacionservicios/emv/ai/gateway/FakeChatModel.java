package com.nacionservicios.emv.ai.gateway;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;

/** ChatModel falso: ningun test llama a un proveedor real. */
public class FakeChatModel implements ChatModel {

    public final List<Prompt> prompts = new ArrayList<>();
    private final Function<Integer, Object> behavior;

    public FakeChatModel(Function<Integer, Object> behavior) {
        this.behavior = behavior;
    }

    public static FakeChatModel replying(String text) {
        return new FakeChatModel(call -> text);
    }

    @Override
    public ChatResponse call(Prompt prompt) {
        prompts.add(prompt);
        Object result = behavior.apply(prompts.size());
        if (result instanceof RuntimeException ex) {
            throw ex;
        }
        var metadata = ChatResponseMetadata.builder()
                .model("fake-model")
                .usage(new DefaultUsage(10, 5))
                .build();
        return ChatResponse.builder()
                .generations(List.of(new Generation(
                        AssistantMessage.builder().content((String) result).build())))
                .metadata(metadata)
                .build();
    }
}
