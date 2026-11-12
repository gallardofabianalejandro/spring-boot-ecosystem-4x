package com.nacionservicios.emv.decision.autoconfigure;

import com.nacionservicios.emv.ai.autoconfigure.AiAutoConfiguration;
import com.nacionservicios.emv.ai.gateway.AiGateway;
import com.nacionservicios.emv.ai.redaction.RedactionService;
import com.nacionservicios.emv.decision.gateway.DecisionGateway;
import com.nacionservicios.emv.decision.gateway.DefaultDecisionGateway;
import com.nacionservicios.emv.decision.provider.DecisionProvider;
import com.nacionservicios.emv.decision.provider.DecisionRule;
import com.nacionservicios.emv.decision.provider.JevDecisionProvider;
import com.nacionservicios.emv.decision.provider.LlmDecisionProvider;
import com.nacionservicios.emv.decision.provider.RulesDecisionProvider;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.util.StringUtils;

@AutoConfiguration(after = AiAutoConfiguration.class)
@EnableConfigurationProperties(DecisionPlatformProperties.class)
@ConditionalOnProperty(prefix = "app.infra.decision", name = "enabled", matchIfMissing = true)
public class DecisionAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    RulesDecisionProvider rulesDecisionProvider(ObjectProvider<DecisionRule> rules) {
        return new RulesDecisionProvider(rules.orderedStream().toList());
    }

    @Bean
    @ConditionalOnMissingBean(DecisionGateway.class)
    DecisionGateway decisionGateway(
            DecisionPlatformProperties props,
            RulesDecisionProvider rules,
            ObjectProvider<AiGateway> ai,
            ObjectProvider<RedactionService> redaction,
            ObjectProvider<MeterRegistry> registry) {
        DecisionProvider primary = switch (props.provider()) {
            case "rules" -> rules;
            case "llm" -> new LlmDecisionProvider(ai.getIfAvailable(() -> {
                throw new IllegalStateException("app.infra.decision.provider=llm requiere un AiGateway (ai-spring-boot-starter + proveedor Spring AI)");
            }));
            case "jev" -> jev(props.jev());
            default -> throw new IllegalStateException("app.infra.decision.provider desconocido: '" + props.provider()
                    + "' (validos: rules, llm, jev)");
        };
        if (primary.external() && props.allowedFields().isEmpty()) {
            throw new IllegalStateException("app.infra.decision.allowed-fields es obligatorio con un proveedor externo ("
                    + primary.name() + "): lista los unicos campos del estado que pueden salir del banco");
        }
        return new DefaultDecisionGateway(
                primary,
                rules,
                props.allowedFields(),
                props.minConfidence(),
                redaction.getIfAvailable(RedactionService::new),
                registry.getIfAvailable());
    }

    private static DecisionProvider jev(DecisionPlatformProperties.Jev jev) {
        if (!StringUtils.hasText(jev.apiKey())) {
            throw new IllegalStateException("app.infra.decision.jev.api-key es obligatorio con provider=jev (usar ${TYPESAFE_API_KEY})");
        }
        return new JevDecisionProvider(jev.baseUrl(), jev.apiKey(), jev.model(), jev.timeout());
    }
}
