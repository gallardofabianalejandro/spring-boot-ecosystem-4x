package com.nacionservicios.emv.core.autoconfigure;

import com.nacionservicios.emv.core.idempotency.IdempotentExecutor;
import com.nacionservicios.emv.core.idempotency.web.IdempotentAspect;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.web.context.request.RequestContextHolder;
import tools.jackson.databind.json.JsonMapper;

/**
 * Registra el aspecto de {@code @Idempotent}. Va separada de {@link CoreAutoConfiguration} para que un worker sin
 * web, AOP o Jackson siga arrancando sin cargar estas clases.
 */
@AutoConfiguration(after = CoreAutoConfiguration.class)
@EnableConfigurationProperties(IdempotencyWebProperties.class)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnClass({RequestContextHolder.class, Aspect.class, JsonMapper.class})
@ConditionalOnBean(IdempotentExecutor.class)
@ConditionalOnProperty(prefix = "app.infra.idempotency.web", name = "enabled", matchIfMissing = true)
public class IdempotencyWebAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(IdempotentAspect.class)
    public IdempotentAspect idempotentAspect(IdempotentExecutor executor, ObjectProvider<JsonMapper> mapper,
                                             IdempotencyWebProperties properties) {
        return new IdempotentAspect(executor, mapper.getIfAvailable(() -> JsonMapper.builder().build()),
                properties.header());
    }
}
