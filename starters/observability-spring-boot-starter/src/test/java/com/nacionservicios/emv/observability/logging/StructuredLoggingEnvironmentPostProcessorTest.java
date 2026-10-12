package com.nacionservicios.emv.observability.logging;

import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;

class StructuredLoggingEnvironmentPostProcessorTest {

    private final StructuredLoggingEnvironmentPostProcessor processor =
            new StructuredLoggingEnvironmentPostProcessor();
    private final SpringApplication application = new SpringApplication();

    @Test
    void whenStructuredLoggingNotRequested_thenLeavesEnvironmentUntouched() {
        MockEnvironment environment = new MockEnvironment();

        processor.postProcessEnvironment(environment, application);

        assertThat(environment.getPropertySources()
                .contains(StructuredLoggingEnvironmentPostProcessor.PROPERTY_SOURCE_NAME)).isFalse();
        assertThat(environment.getProperty(StructuredLoggingEnvironmentPostProcessor.APPLICATION_FIELD_PROPERTY))
                .isNull();
    }

    @Test
    void whenConsoleFormatSet_thenAddsApplicationField() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("logging.structured.format.console", "logstash")
                .withProperty("spring.application.name", "pagos-svc");

        processor.postProcessEnvironment(environment, application);

        assertThat(environment.getProperty(StructuredLoggingEnvironmentPostProcessor.APPLICATION_FIELD_PROPERTY))
                .isEqualTo("pagos-svc");
    }

    @Test
    void whenFileFormatSet_thenAddsApplicationField() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("logging.structured.format.file", "ecs")
                .withProperty("spring.application.name", "pagos-svc");

        processor.postProcessEnvironment(environment, application);

        assertThat(environment.getProperty(StructuredLoggingEnvironmentPostProcessor.APPLICATION_FIELD_PROPERTY))
                .isEqualTo("pagos-svc");
    }

    @Test
    void whenApplicationNameMissing_thenFallsBackToUnknown() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("logging.structured.format.console", "logstash");

        processor.postProcessEnvironment(environment, application);

        assertThat(environment.getProperty(StructuredLoggingEnvironmentPostProcessor.APPLICATION_FIELD_PROPERTY))
                .isEqualTo("unknown");
    }

    @Test
    void whenConsumerDefinesApplicationField_thenConsumerValueWins() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("logging.structured.format.console", "logstash")
                .withProperty("spring.application.name", "pagos-svc")
                .withProperty(StructuredLoggingEnvironmentPostProcessor.APPLICATION_FIELD_PROPERTY, "custom");

        processor.postProcessEnvironment(environment, application);

        assertThat(environment.getProperty(StructuredLoggingEnvironmentPostProcessor.APPLICATION_FIELD_PROPERTY))
                .isEqualTo("custom");
    }

    @Test
    void whenStarterDisabled_thenLeavesEnvironmentUntouched() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("logging.structured.format.console", "logstash")
                .withProperty("app.infra.observability.enabled", "false");

        processor.postProcessEnvironment(environment, application);

        assertThat(environment.getProperty(StructuredLoggingEnvironmentPostProcessor.APPLICATION_FIELD_PROPERTY))
                .isNull();
    }

    @Test
    void whenAppliedTwice_thenDoesNotDuplicatePropertySource() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("logging.structured.format.console", "logstash");

        processor.postProcessEnvironment(environment, application);
        processor.postProcessEnvironment(environment, application);

        long count = environment.getPropertySources().stream()
                .filter(ps -> StructuredLoggingEnvironmentPostProcessor.PROPERTY_SOURCE_NAME.equals(ps.getName()))
                .count();
        assertThat(count).isEqualTo(1);
    }
}
