package com.nacionservicios.emv.redis.keyvalue;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import tools.jackson.databind.json.JsonMapper;

/**
 * {@link KeyValueStore} sobre un hash de Redis (campos {@code val} y {@code ver}). Las escrituras condicionales corren
 * en un script Lua: comparar la version y escribir es una sola operacion atomica del servidor.
 */
public class RedisKeyValueStore<V> implements KeyValueStore<V> {

    private static final String WRITE_IF = """
            local cur = redis.call('HGET', KEYS[1], 'ver')
            if not cur then cur = 0 else cur = tonumber(cur) end
            if ARGV[1] ~= '*' and cur ~= tonumber(ARGV[1]) then return -1 end
            local nxt = cur + 1
            redis.call('HSET', KEYS[1], 'val', ARGV[2], 'ver', nxt)
            redis.call('PEXPIRE', KEYS[1], ARGV[3])
            return nxt
            """;
    private static final String DELETE_IF = """
            local cur = redis.call('HGET', KEYS[1], 'ver')
            if cur and tonumber(cur) == tonumber(ARGV[1]) then return redis.call('DEL', KEYS[1]) end
            return 0
            """;

    private final StringRedisTemplate redis;
    private final JsonMapper json;
    private final Class<V> type;
    private final String prefix;
    private final DefaultRedisScript<Long> writeIf = new DefaultRedisScript<>(WRITE_IF, Long.class);
    private final DefaultRedisScript<Long> deleteIf = new DefaultRedisScript<>(DELETE_IF, Long.class);

    public RedisKeyValueStore(StringRedisTemplate redis, JsonMapper json, Class<V> type, String namespace) {
        this.redis = redis;
        this.json = json;
        this.type = type;
        this.prefix = "kv:" + namespace + ":";
    }

    @Override
    public Optional<Versioned<V>> get(String key) {
        var entries = redis.<String, String>opsForHash().multiGet(prefix + key, List.of("val", "ver"));
        if (entries.get(0) == null || entries.get(1) == null) {
            return Optional.empty();
        }
        return Optional.of(new Versioned<>(json.readValue(entries.get(0), type), Long.parseLong(entries.get(1))));
    }

    @Override
    public Versioned<V> put(String key, V value, Duration ttl) {
        return write(key, "*", value, ttl).orElseThrow();
    }

    @Override
    public Optional<Versioned<V>> putIfVersion(String key, long expectedVersion, V value, Duration ttl) {
        return write(key, String.valueOf(expectedVersion), value, ttl);
    }

    @Override
    public boolean deleteIfVersion(String key, long expectedVersion) {
        Long deleted = redis.execute(deleteIf, List.of(prefix + key), String.valueOf(expectedVersion));
        return deleted != null && deleted == 1L;
    }

    @Override
    public void delete(String key) {
        redis.delete(prefix + key);
    }

    private Optional<Versioned<V>> write(String key, String expected, V value, Duration ttl) {
        Long version = redis.execute(writeIf, List.of(prefix + key), expected, json.writeValueAsString(value),
                String.valueOf(ttl.toMillis()));
        return version == null || version < 0 ? Optional.empty() : Optional.of(new Versioned<>(value, version));
    }
}
