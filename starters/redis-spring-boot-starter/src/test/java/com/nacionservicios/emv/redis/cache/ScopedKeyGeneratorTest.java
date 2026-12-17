package com.nacionservicios.emv.redis.cache;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Method;
import org.junit.jupiter.api.Test;

class ScopedKeyGeneratorTest {

    static class Svc {
        String profile() {
            return null;
        }

        String byId(String id) {
            return null;
        }
    }

    private static Method m(String name, Class<?>... types) throws Exception {
        return Svc.class.getDeclaredMethod(name, types);
    }

    @Test
    void generate_whenDifferentScopes_thenDifferentKeys() throws Exception {
        var alice = new ScopedKeyGenerator(() -> "tenant-1:alice");
        var bob = new ScopedKeyGenerator(() -> "tenant-1:bob");

        var a = alice.generate(new Svc(), m("profile"));
        var b = bob.generate(new Svc(), m("profile"));

        assertThat(a).isNotEqualTo(b);
        assertThat(a.toString()).contains("alice");
    }

    @Test
    void generate_whenNoParamsAndNoScope_thenFailsInsteadOfSharingOneKeyForEveryone() throws Exception {
        var gen = new ScopedKeyGenerator(null);

        assertThatThrownBy(() -> gen.generate(new Svc(), m("profile")))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("profile");
    }

    @Test
    void generate_whenScopeIsBlank_thenFails() throws Exception {
        var gen = new ScopedKeyGenerator(() -> " ");

        assertThatThrownBy(() -> gen.generate(new Svc(), m("byId", String.class), "7"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("alcance");
    }

    @Test
    void generate_whenParamsWithoutScopeProvider_thenKeyHasMethodAndParams() throws Exception {
        var gen = new ScopedKeyGenerator(null);

        assertThat(gen.generate(new Svc(), m("byId", String.class), "7").toString()).contains("byId").contains("7");
    }
}
