package com.nacionservicios.emv.redis.cache;

import com.github.benmanes.caffeine.cache.Cache;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import org.springframework.cache.support.SimpleValueWrapper;

/** L1 Caffeine local delante de la cache de Redis (L2); evict y clear se propagan a las otras instancias. */
public class HybridCache implements org.springframework.cache.Cache {

    private final org.springframework.cache.Cache l2;
    private final Cache<String, ValueWrapper> l1;
    private final Consumer<String> invalidations;

    HybridCache(org.springframework.cache.Cache l2, Cache<String, ValueWrapper> l1, Consumer<String> invalidations) {
        this.l2 = l2;
        this.l1 = l1;
        this.invalidations = invalidations;
    }

    @Override
    public String getName() {
        return l2.getName();
    }

    @Override
    public Object getNativeCache() {
        return l2.getNativeCache();
    }

    @Override
    public ValueWrapper get(Object key) {
        var k = String.valueOf(key);
        var hit = l1.getIfPresent(k);
        if (hit != null) {
            return hit;
        }
        var found = l2.get(key);
        if (found != null) {
            l1.put(k, found);
        }
        return found;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T get(Object key, Class<T> type) {
        var wrapper = get(key);
        var value = wrapper == null ? null : wrapper.get();
        if (value != null && type != null && !type.isInstance(value)) {
            throw new IllegalStateException("Cached value is not of required type [" + type.getName() + "]: " + value);
        }
        return (T) value;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T get(Object key, Callable<T> valueLoader) {
        var hit = l1.getIfPresent(String.valueOf(key));
        if (hit != null) {
            return (T) hit.get();
        }
        T value = l2.get(key, valueLoader);
        l1.put(String.valueOf(key), new SimpleValueWrapper(value));
        return value;
    }

    @Override
    public void put(Object key, Object value) {
        l2.put(key, value);
        l1.put(String.valueOf(key), new SimpleValueWrapper(value));
    }

    @Override
    public ValueWrapper putIfAbsent(Object key, Object value) {
        var existing = l2.putIfAbsent(key, value);
        l1.put(String.valueOf(key), existing != null ? existing : new SimpleValueWrapper(value));
        return existing;
    }

    @Override
    public void evict(Object key) {
        l2.evict(key);
        dropLocalAndPublish(key);
    }

    @Override
    public boolean evictIfPresent(Object key) {
        var removed = l2.evictIfPresent(key);
        dropLocalAndPublish(key);
        return removed;
    }

    @Override
    public void clear() {
        l2.clear();
        clearLocalAndPublish();
    }

    @Override
    public boolean invalidate() {
        var result = l2.invalidate();
        clearLocalAndPublish();
        return result;
    }

    void evictLocal(String key) {
        l1.invalidate(key);
    }

    void clearLocal() {
        l1.invalidateAll();
    }

    boolean cachedLocally(Object key) {
        return l1.getIfPresent(String.valueOf(key)) != null;
    }

    private void dropLocalAndPublish(Object key) {
        l1.invalidate(String.valueOf(key));
        invalidations.accept(HybridCacheManager.message(getName(), String.valueOf(key)));
    }

    private void clearLocalAndPublish() {
        l1.invalidateAll();
        invalidations.accept(HybridCacheManager.message(getName(), null));
    }
}
