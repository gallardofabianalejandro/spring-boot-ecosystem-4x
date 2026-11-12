package com.nacionservicios.emv.ai.autoconfigure;

import com.nacionservicios.emv.ai.gateway.AiGateway;
import com.nacionservicios.emv.ai.gateway.SpringAiGateway;
import com.nacionservicios.emv.ai.redaction.RedactionService;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

@AutoConfiguration(afterName = "org.springframework.ai.model.chat.client.autoconfigure.ChatClientAutoConfiguration")
@EnableConfigurationProperties(AiPlatformProperties.class)
@ConditionalOnClass(ChatClient.class)
@ConditionalOnProperty(prefix = "app.infra.ai", name = "enabled", matchIfMissing = true)
public class AiAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    RedactionService redactionService() {
        return new RedactionService();
    }

    @Bean
    @ConditionalOnBean(ChatClient.Builder.class)
    @ConditionalOnMissingBean(AiGateway.class)
    AiGateway aiGateway(
            ChatClient.Builder builder,
            RedactionService redaction,
            AiPlatformProperties props,
            ObjectProvider<MeterRegistry> registry) {
        return new SpringAiGateway(builder, redaction, props, registry.getIfAvailable());
    }
}
