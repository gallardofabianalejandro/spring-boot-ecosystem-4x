package com.nacionservicios.emv.observability.autoconfigure;

import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.instrumentation.logback.appender.v1_0.OpenTelemetryAppender;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Lazy;

/**
 * Conecta el appender de logback de OpenTelemetry con la instancia de {@link OpenTelemetry} de Boot, para exportar
 * logs por OTLP. El appender no viene con Boot: el servicio lo declara en su {@code logback-spring.xml} y este starter
 * le entrega la instancia al arrancar.
 *
 * <p>El bean es {@link Lazy @Lazy(false)} a proposito: con {@code spring.main.lazy-initialization=true} (perfil local)
 * nadie lo pide y, sin esto, el appender quedaba sin instancia y los logs no salian.
 */
@AutoConfiguration(afterName = "org.springframework.boot.opentelemetry.autoconfigure.OpenTelemetrySdkAutoConfiguration")
@ConditionalOnClass({OpenTelemetry.class, OpenTelemetryAppender.class})
@ConditionalOnProperty(prefix = "app.infra.observability", name = "enabled", matchIfMissing = true)
public class OpenTelemetryLogAppenderAutoConfiguration {

    @Bean
    @Lazy(false)
    @ConditionalOnBean(OpenTelemetry.class)
    @ConditionalOnMissingBean(name = "openTelemetryLogAppenderInstaller")
    public InitializingBean openTelemetryLogAppenderInstaller(OpenTelemetry openTelemetry) {
        return () -> OpenTelemetryAppender.install(openTelemetry);
    }
}
