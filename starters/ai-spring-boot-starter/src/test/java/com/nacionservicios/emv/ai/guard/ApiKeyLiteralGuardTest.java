package com.nacionservicios.emv.ai.guard;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.origin.OriginTrackedValue;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

class ApiKeyLiteralGuardTest {

    private static final String APP_CONFIG = "Config resource 'class path resource [application.yml]'";

    private final ApiKeyLiteralGuard guard = new ApiKeyLiteralGuard();

    private StandardEnvironment envWith(String sourceName, Map<String, Object> props) {
        var env = new StandardEnvironment();
        env.getPropertySources().addFirst(new MapPropertySource(sourceName, props));
        return env;
    }

    @Test
    void postProcess_whenLiteralKeyInApplicationConfig_thenFailsWithoutLeakingTheKey() {
        var env = envWith(APP_CONFIG, Map.of("spring.ai.anthropic.api-key", "sk-ant-literal"));

        assertThatThrownBy(() -> guard.postProcessEnvironment(env, null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("spring.ai.anthropic.api-key")
                .hasMessageNotContaining("sk-ant-literal");
    }

    @Test
    void postProcess_whenKeyIsPlaceholder_thenOk() {
        var env = envWith(APP_CONFIG, Map.of("spring.ai.anthropic.api-key", "${ANTHROPIC_API_KEY}"));

        assertThatCode(() -> guard.postProcessEnvironment(env, null)).doesNotThrowAnyException();
    }

    @Test
    void postProcess_whenKeyComesFromEnvironmentVariables_thenOk() {
        var env = envWith("systemEnvironment", Map.of("spring.ai.anthropic.api-key", "sk-ant-from-env"));

        assertThatCode(() -> guard.postProcessEnvironment(env, null)).doesNotThrowAnyException();
    }

    @Test
    void postProcess_whenAllowLiteralFlag_thenOk() {
        var env = envWith(
                APP_CONFIG,
                Map.of("spring.ai.anthropic.api-key", "sk-ant-literal", "app.infra.ai.allow-literal-api-key", "true"));

        assertThatCode(() -> guard.postProcessEnvironment(env, null)).doesNotThrowAnyException();
    }

    @Test
    void postProcess_whenOriginTrackedLiteral_thenFails() {
        var tracked = OriginTrackedValue.of("sk-literal");
        var env = envWith("Config resource 'file [application.yml]'", Map.of("spring.ai.openai.api-key", tracked));

        assertThatThrownBy(() -> guard.postProcessEnvironment(env, null)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void postProcess_whenModuleDisabled_thenOk() {
        var env = envWith(
                APP_CONFIG, Map.of("spring.ai.anthropic.api-key", "sk-literal", "app.infra.ai.enabled", "false"));

        assertThatCode(() -> guard.postProcessEnvironment(env, null)).doesNotThrowAnyException();
    }

    @Test
    void postProcess_whenLiteralJevKeyInApplicationConfig_thenFails() {
        var env = envWith(APP_CONFIG, Map.of("app.infra.decision.jev.api-key", "tsk-literal"));

        assertThatThrownBy(() -> guard.postProcessEnvironment(env, null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("app.infra.decision.jev.api-key")
                .hasMessageNotContaining("tsk-literal");
    }
}
