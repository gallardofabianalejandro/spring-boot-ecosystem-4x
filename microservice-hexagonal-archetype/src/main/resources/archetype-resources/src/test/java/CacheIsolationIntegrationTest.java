package ${package};

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

/** Dos claves distintas no se pisan en Redis y un @CacheEvict limpia solo su clave. */
@SpringBootTest
@Import({TestcontainersConfig.class, CacheIsolationIntegrationTest.IsolationConfig.class})
@ActiveProfiles("test")
class CacheIsolationIntegrationTest {

    private static final String CACHE = "isolation";

    private final CacheManager cacheManager;
    private final CountingLookup lookup;

    @Autowired
    CacheIsolationIntegrationTest(CacheManager cacheManager, CountingLookup lookup) {
        this.cacheManager = cacheManager;
        this.lookup = lookup;
    }

    @BeforeEach
    void cleanCache() {
        cacheManager.getCache(CACHE).clear();
        lookup.reset();
    }

    @Test
    void find_whenKeysDiffer_thenEachKeyKeepsItsOwnValue() {
        assertThat(lookup.find("a")).isEqualTo("value-a");
        assertThat(lookup.find("b")).isEqualTo("value-b");

        assertThat(lookup.find("a")).isEqualTo("value-a");
        assertThat(lookup.find("b")).isEqualTo("value-b");
        assertThat(lookup.calls("a")).isEqualTo(1);
        assertThat(lookup.calls("b")).isEqualTo(1);
    }

    @Test
    void evict_whenOneKeyEvicted_thenOtherKeyStaysCached() {
        lookup.find("a");
        lookup.find("b");

        lookup.evict("a");

        lookup.find("a");
        lookup.find("b");
        assertThat(lookup.calls("a")).isEqualTo(2);
        assertThat(lookup.calls("b")).isEqualTo(1);
    }

    static class CountingLookup {

        private final Map<String, AtomicInteger> calls = new ConcurrentHashMap<>();

        @Cacheable(cacheNames = CACHE, key = "#id")
        public String find(String id) {
            calls.computeIfAbsent(id, k -> new AtomicInteger()).incrementAndGet();
            return "value-" + id;
        }

        @CacheEvict(cacheNames = CACHE, key = "#id")
        public void evict(String id) {
        }

        int calls(String id) {
            return calls.getOrDefault(id, new AtomicInteger()).get();
        }

        void reset() {
            calls.clear();
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class IsolationConfig {

        @Bean
        CountingLookup countingLookup() {
            return new CountingLookup();
        }
    }
}
