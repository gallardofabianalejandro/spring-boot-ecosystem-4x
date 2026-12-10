package ${package}.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThatCode;

import org.junit.jupiter.api.Test;
import org.springframework.cache.concurrent.ConcurrentMapCache;

class CacheConfigTest {

    @Test
    void errorHandler_whenTheCacheFails_thenSwallowsTheError() {
        var handler = new CacheConfig().errorHandler();
        var cache = new ConcurrentMapCache("products");
        var down = new IllegalStateException("redis caido");

        assertThatCode(() -> {
                    handler.handleCacheGetError(down, cache, "k");
                    handler.handleCachePutError(down, cache, "k", "v");
                    handler.handleCacheEvictError(down, cache, "k");
                    handler.handleCacheClearError(down, cache);
                })
                .doesNotThrowAnyException();
    }
}
