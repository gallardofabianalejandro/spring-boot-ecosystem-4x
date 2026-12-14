package com.nacionservicios.emv.graphql.env;

import org.junit.jupiter.api.Test;
import org.springframework.core.env.StandardEnvironment;

import static org.assertj.core.api.Assertions.assertThat;

class ProductionDefaultsEnvironmentPostProcessorTest {

    private final ProductionDefaultsEnvironmentPostProcessor processor = new ProductionDefaultsEnvironmentPostProcessor();

    @Test
    void postProcess_whenProductionProfile_thenIntrospectionAndGraphiqlOff() {
        var env = env("production");

        processor.postProcessEnvironment(env, null);

        assertThat(env.getProperty("spring.graphql.schema.introspection.enabled")).isEqualTo("false");
        assertThat(env.getProperty("spring.graphql.graphiql.enabled")).isEqualTo("false");
    }

    @Test
    void postProcess_whenProdProfile_thenAlsoApplies() {
        var env = env("prod");

        processor.postProcessEnvironment(env, null);

        assertThat(env.getProperty("spring.graphql.schema.introspection.enabled")).isEqualTo("false");
    }

    @Test
    void postProcess_whenProductionAndUserEnabledIntrospection_thenStillForcedOff() {
        var env = env("production");
        env.setProperty("spring.graphql.schema.introspection.enabled", "true");

        processor.postProcessEnvironment(env, null);

        assertThat(env.getProperty("spring.graphql.schema.introspection.enabled")).isEqualTo("false");
    }

    @Test
    void postProcess_whenOptInFlag_thenLeavesAsIs() {
        var env = env("production");
        env.setProperty("app.infra.graphql.introspection-in-production", "true");

        processor.postProcessEnvironment(env, null);

        assertThat(env.getProperty("spring.graphql.schema.introspection.enabled")).isNull();
    }

    @Test
    void postProcess_whenOtherProfile_thenLeavesAsIs() {
        var env = env("dev");

        processor.postProcessEnvironment(env, null);

        assertThat(env.getProperty("spring.graphql.schema.introspection.enabled")).isNull();
        assertThat(env.getProperty("spring.graphql.graphiql.enabled")).isNull();
    }

    @Test
    void postProcess_whenStarterDisabled_thenLeavesAsIs() {
        var env = env("production");
        env.setProperty("app.infra.graphql.enabled", "false");

        processor.postProcessEnvironment(env, null);

        assertThat(env.getProperty("spring.graphql.schema.introspection.enabled")).isNull();
    }

    @Test
    void postProcess_whenAppliedTwice_thenDoesNotDuplicateSource() {
        var env = env("production");

        processor.postProcessEnvironment(env, null);
        processor.postProcessEnvironment(env, null);

        assertThat(env.getPropertySources().stream()
                .filter(s -> s.getName().equals(ProductionDefaultsEnvironmentPostProcessor.PROPERTY_SOURCE_NAME)))
                .hasSize(1);
    }

    private MockEnvironmentWrapper env(String profile) {
        var env = new MockEnvironmentWrapper();
        env.setActiveProfiles(profile);
        return env;
    }

    static class MockEnvironmentWrapper extends StandardEnvironment {
        void setProperty(String key, String value) {
            getPropertySources().addFirst(new org.springframework.core.env.MapPropertySource(
                    "test-" + key, java.util.Map.of(key, value)));
        }
    }
}
