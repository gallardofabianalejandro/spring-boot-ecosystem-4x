package com.nacionservicios.emv.redis.cache;

import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

/** Canal pub/sub de Redis por el que viajan las invalidaciones del L1. */
public class RedisInvalidationChannel {

    private final StringRedisTemplate template;
    private final String channel;

    public RedisInvalidationChannel(StringRedisTemplate template, String channel) {
        this.template = template;
        this.channel = channel;
    }

    public void publish(String payload) {
        template.convertAndSend(channel, payload);
    }

    public void subscribe(RedisMessageListenerContainer container, Consumer<String> onMessage) {
        container.addMessageListener(
                (message, pattern) -> onMessage.accept(new String(message.getBody(), StandardCharsets.UTF_8)),
                new ChannelTopic(channel));
    }
}
