package com.nacionservicios.emv.observability.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.instrumentation.logback.appender.v1_0.OpenTelemetryAppender;
import io.opentelemetry.sdk.OpenTelemetrySdk;
import io.opentelemetry.sdk.common.CompletableResultCode;
import io.opentelemetry.sdk.logs.SdkLoggerProvider;
import io.opentelemetry.sdk.logs.data.LogRecordData;
import io.opentelemetry.sdk.logs.export.LogRecordExporter;
import io.opentelemetry.sdk.logs.export.SimpleLogRecordProcessor;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.boot.LazyInitializationBeanFactoryPostProcessor;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

class OpenTelemetryLogAppenderAutoConfigurationTest {

    private static final String INSTALLER = "openTelemetryLogAppenderInstaller";

    private static final class CapturingExporter implements LogRecordExporter {
        private final List<LogRecordData> records = new CopyOnWriteArrayList<>();

        @Override
        public CompletableResultCode export(Collection<LogRecordData> logs) {
            records.addAll(logs);
            return CompletableResultCode.ofSuccess();
        }

        @Override
        public CompletableResultCode flush() {
            return CompletableResultCode.ofSuccess();
        }

        @Override
        public CompletableResultCode shutdown() {
            return CompletableResultCode.ofSuccess();
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class SdkConfig {
        static final CapturingExporter EXPORTER = new CapturingExporter();

        @Bean
        OpenTelemetry openTelemetry() {
            var provider = SdkLoggerProvider.builder()
                    .addLogRecordProcessor(SimpleLogRecordProcessor.create(EXPORTER))
                    .build();
            return OpenTelemetrySdk.builder().setLoggerProvider(provider).build();
        }
    }

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(OpenTelemetryLogAppenderAutoConfiguration.class));

    @Test
    void installer_whenOpenTelemetryBeanExists_thenRegistered() {
        runner.withUserConfiguration(SdkConfig.class).run(context -> assertThat(context).hasBean(INSTALLER));
    }

    @Test
    void installer_whenNoOpenTelemetryBean_thenNotRegistered() {
        runner.run(context -> assertThat(context).doesNotHaveBean(INSTALLER));
    }

    @Test
    void installer_whenStarterDisabled_thenNotRegistered() {
        runner.withUserConfiguration(SdkConfig.class)
                .withPropertyValues("app.infra.observability.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(INSTALLER));
    }

    @Test
    void installer_whenLazyInitializationIsOn_thenStillCreatedAtStartup() {
        runner.withUserConfiguration(SdkConfig.class)
                .withInitializer(ctx -> ctx.addBeanFactoryPostProcessor(new LazyInitializationBeanFactoryPostProcessor()))
                .run(context -> assertThat(context.getBeanFactory().containsSingleton(INSTALLER))
                        .as("el instalador no debe quedar perezoso")
                        .isTrue());
    }

    @Test
    void installer_whenContextStarted_thenLogbackRecordsReachTheSdk() {
        var loggerContext = (LoggerContext) LoggerFactory.getILoggerFactory();
        var appender = new OpenTelemetryAppender();
        appender.setContext(loggerContext);
        appender.start();
        Logger logger = loggerContext.getLogger("otel.starter.test");
        logger.setAdditive(false);
        logger.addAppender(appender);
        SdkConfig.EXPORTER.records.clear();
        try {
            runner.withUserConfiguration(SdkConfig.class).run(context -> {
                logger.info("mensaje de prueba {}", 7);

                assertThat(SdkConfig.EXPORTER.records).hasSize(1);
                assertThat(SdkConfig.EXPORTER.records.get(0).getBodyValue().asString())
                        .isEqualTo("mensaje de prueba 7");
            });
        } finally {
            logger.detachAppender(appender);
            appender.stop();
        }
    }
}
