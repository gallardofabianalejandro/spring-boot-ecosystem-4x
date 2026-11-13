package ${package};

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@Import(TestcontainersConfig.class)
@ActiveProfiles("test")
class RedisCacheIntegrationTest {

    private final CacheManager cacheManager;

    @Autowired
    RedisCacheIntegrationTest(CacheManager cacheManager) {
        this.cacheManager = cacheManager;
    }

    @Test
    void cache_whenValueStored_thenReadBackFromRedis() {
        assertThat(cacheManager).isInstanceOf(RedisCacheManager.class);
        var cache = cacheManager.getCache("smoke");
        assertThat(cache).isNotNull();

        cache.put("k", "v");

        assertThat(cache.get("k", String.class)).isEqualTo("v");
    }
}
