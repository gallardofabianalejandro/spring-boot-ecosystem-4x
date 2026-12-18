package com.nacionservicios.emv.redis.cache;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cache.concurrent.ConcurrentMapCache;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;

class HybridCacheTest {

    /** L2 de prueba que cuenta las lecturas, para probar que un acierto de L1 no lo toca. */
    static class CountingCache extends ConcurrentMapCache {
        final AtomicInteger reads = new AtomicInteger();

        CountingCache(String name) {
            super(name);
        }

        @Override
        protected Object lookup(Object key) {
            reads.incrementAndGet();
            return super.lookup(key);
        }

        @Override
        public <T> T get(Object key, Callable<T> valueLoader) {
            reads.incrementAndGet();
            return super.get(key, valueLoader);
        }
    }

    static class CountingManager extends ConcurrentMapCacheManager {
        @Override
        protected org.springframework.cache.Cache createConcurrentMapCache(String name) {
            return new CountingCache(name);
        }
    }

    final List<String> published = new ArrayList<>();
    CountingManager l2;
    HybridCacheManager a;
    HybridCacheManager b;

    @BeforeEach
    void setUp() {
        l2 = new CountingManager();
        a = new HybridCacheManager(l2, Duration.ofSeconds(30), 100, msg -> {
            published.add(msg);
            b.onMessage(msg);
        });
        b = new HybridCacheManager(l2, Duration.ofSeconds(30), 100, msg -> a.onMessage(msg));
    }

    int l2Reads() {
        return ((CountingCache) l2.getCache("c")).reads.get();
    }

    @Test
    void get_whenL1Hit_thenDoesNotTouchL2() {
        var cache = a.getCache("c");
        cache.put("k", "v");
        int before = l2Reads();

        assertThat(cache.get("k", String.class)).isEqualTo("v");
        assertThat(cache.get("k", () -> "otro")).isEqualTo("v");
        assertThat(l2Reads()).isEqualTo(before);
    }

    @Test
    void get_whenL2HitAndL1Empty_thenPopulatesL1() {
        l2.getCache("c").put("k", "v");
        var cache = (HybridCache) b.getCache("c");

        assertThat(cache.cachedLocally("k")).isFalse();
        assertThat(cache.get("k").get()).isEqualTo("v");
        assertThat(cache.cachedLocally("k")).isTrue();
        int reads = l2Reads();
        assertThat(cache.get("k").get()).isEqualTo("v");
        assertThat(l2Reads()).isEqualTo(reads);
    }

    @Test
    void get_whenMissEverywhere_thenLoaderRunsOnceAndFillsBothLevels() {
        var cache = (HybridCache) a.getCache("c");
        var calls = new AtomicInteger();

        assertThat(cache.get("k", () -> "v" + calls.incrementAndGet())).isEqualTo("v1");
        assertThat(cache.get("k", () -> "v" + calls.incrementAndGet())).isEqualTo("v1");
        assertThat(calls).hasValue(1);
        assertThat(cache.cachedLocally("k")).isTrue();
        assertThat(l2.getCache("c").get("k").get()).isEqualTo("v1");
    }

    @Test
    void put_thenWritesL2AndPopulatesL1() {
        var cache = (HybridCache) a.getCache("c");
        cache.put("k", "v");

        assertThat(l2.getCache("c").get("k").get()).isEqualTo("v");
        assertThat(cache.cachedLocally("k")).isTrue();
    }

    @Test
    void evict_thenClearsBothLevelsAndPropagatesToOtherInstance() {
        var ca = (HybridCache) a.getCache("c");
        var cb = (HybridCache) b.getCache("c");
        ca.put("k", "v");
        assertThat(cb.get("k").get()).isEqualTo("v");
        assertThat(cb.cachedLocally("k")).isTrue();

        ca.evict("k");

        assertThat(published).hasSize(1);
        assertThat(ca.cachedLocally("k")).isFalse();
        assertThat(cb.cachedLocally("k")).isFalse();
        assertThat(l2.getCache("c").get("k")).isNull();
        assertThat(cb.get("k")).isNull();
    }

    @Test
    void clear_thenPropagatesAndDropsEveryLocalEntry() {
        var ca = (HybridCache) a.getCache("c");
        var cb = (HybridCache) b.getCache("c");
        ca.put("k1", "v");
        ca.put("k2", "v");
        cb.get("k1");
        cb.get("k2");

        ca.clear();

        assertThat(cb.cachedLocally("k1")).isFalse();
        assertThat(cb.cachedLocally("k2")).isFalse();
        assertThat(ca.cachedLocally("k1")).isFalse();
    }

    @Test
    void onMessage_whenItIsOwn_thenIgnoresIt() {
        var cache = (HybridCache) a.getCache("c");
        cache.put("k", "v");
        var own = new ArrayList<String>();
        var solo = new HybridCacheManager(l2, Duration.ofSeconds(30), 100, own::add);
        var sc = (HybridCache) solo.getCache("c");
        sc.put("k", "v");
        sc.evict("k");
        sc.put("k", "v");

        solo.onMessage(own.get(0));

        assertThat(sc.cachedLocally("k")).isTrue();
    }

    @Test
    void onMessage_whenKeyContainsSeparator_thenStillDropsTheRightEntry() {
        var ca = (HybridCache) a.getCache("c");
        var cb = (HybridCache) b.getCache("c");
        ca.put("a|b|c", "v");
        cb.get("a|b|c");

        ca.evict("a|b|c");

        assertThat(cb.cachedLocally("a|b|c")).isFalse();
    }

    @Test
    void onMessage_whenCacheUnknownOrGarbage_thenDoesNotFail() {
        a.onMessage("basura");
        a.onMessage("otra\tE\tnoexiste\tk");
        assertThat(a.getCacheNames()).isNotNull();
    }

    @Test
    void getCache_whenCalledTwice_thenSameInstance() {
        assertThat(a.getCache("c")).isSameAs(a.getCache("c"));
    }
}
