package com.nacionservicios.emv.redis.cache;

import com.github.benmanes.caffeine.cache.Caffeine;
import java.time.Duration;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;

/**
 * Envuelve el CacheManager de Redis (L2) con un L1 Caffeine por instancia. La invalidacion
 * entre instancias viaja por un canal; si se pierde, el L1 vence solo por su TTL.
 */
public class HybridCacheManager implements CacheManager {

    private static final Logger log = LoggerFactory.getLogger(HybridCacheManager.class);
    private static final String SEP = "\t";
    private static final String EVICT = "E";
    private static final String CLEAR = "C";

    private final CacheManager l2;
    private final Duration localTtl;
    private final long localMaxSize;
    private final Consumer<String> publisher;
    private final String instanceId = UUID.randomUUID().toString();
    private final Map<String, HybridCache> caches = new ConcurrentHashMap<>();

    public HybridCacheManager(CacheManager l2, Duration localTtl, long localMaxSize, Consumer<String> publisher) {
        this.l2 = l2;
        this.localTtl = localTtl;
        this.localMaxSize = localMaxSize;
        this.publisher = publisher;
    }

    @Override
    public Cache getCache(String name) {
        var existing = caches.get(name);
        if (existing != null) {
            return existing;
        }
        var remote = l2.getCache(name);
        if (remote == null) {
            return null;
        }
        return caches.computeIfAbsent(name, n -> new HybridCache(remote,
                Caffeine.newBuilder().expireAfterWrite(localTtl).maximumSize(localMaxSize).build(),
                this::publish));
    }

    private void publish(String payload) {
        try {
            publisher.accept(instanceId + SEP + payload);
        } catch (RuntimeException e) {
            log.warn("No se pudo publicar la invalidacion; el L1 de las otras instancias vence por TTL", e);
        }
    }

    @Override
    public Collection<String> getCacheNames() {
        return l2.getCacheNames();
    }

    /** Procesa un mensaje del canal: borra el L1 local salvo que el mensaje sea de esta instancia. */
    public void onMessage(String raw) {
        var parts = raw.split(SEP, 4);
        if (parts.length < 3 || parts[0].equals(instanceId)) {
            return;
        }
        var cache = caches.get(parts[2]);
        if (cache == null) {
            return;
        }
        if (EVICT.equals(parts[1]) && parts.length == 4) {
            cache.evictLocal(parts[3]);
        } else if (CLEAR.equals(parts[1])) {
            cache.clearLocal();
        } else {
            log.debug("Mensaje de invalidacion ignorado: {}", raw);
        }
    }

    /** Cuerpo sin id de instancia: op, cache y clave (la clave va al final y puede tener separadores). */
    static String message(String cacheName, String key) {
        return key == null ? CLEAR + SEP + cacheName : EVICT + SEP + cacheName + SEP + key;
    }
}
