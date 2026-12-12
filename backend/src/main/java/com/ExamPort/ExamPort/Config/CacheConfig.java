package com.ExamPort.ExamPort.Config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.CachingConfigurerSupport;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.cache.support.AbstractCacheManager;
import org.springframework.cache.support.AbstractValueAdaptingCache;
import org.springframework.cache.support.SimpleValueWrapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;

import java.time.Duration;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.function.LongSupplier;

/**
 * Configures cache-aside with shared per-cache TTLs.
 * Uses a fast JVM in-memory TTL cache by default (single-node preview/Azure B1)
 * and RedisCacheManager when CACHE_TYPE=redis is enabled, falling back to MySQL on errors.
 */
@Configuration
public class CacheConfig extends CachingConfigurerSupport {

    private static final Logger logger = LoggerFactory.getLogger(CacheConfig.class);

    static final Duration DEFAULT_TTL = Duration.ofMinutes(10);
    static final Map<String, Duration> CACHE_TTLS = Map.of(
            "publicCourses", Duration.ofMinutes(10),
            "publicStats", Duration.ofMinutes(2),
            "reviewStats", Duration.ofMinutes(10),
            "recentReviews", Duration.ofMinutes(10)
    );

    @Bean
    @ConditionalOnProperty(name = "spring.cache.type", havingValue = "redis")
    public RedisCacheManager cacheManager(RedisConnectionFactory connectionFactory) {
        RedisCacheConfiguration defaultConfig = RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(DEFAULT_TTL)
                .disableCachingNullValues()
                .serializeValuesWith(
                        RedisSerializationContext.SerializationPair.fromSerializer(
                                new GenericJackson2JsonRedisSerializer()
                        )
                );

        Map<String, RedisCacheConfiguration> cacheConfigurations = new HashMap<>();
        CACHE_TTLS.forEach((name, ttl) -> cacheConfigurations.put(name, defaultConfig.entryTtl(ttl)));

        return RedisCacheManager.builder(connectionFactory)
                .cacheDefaults(defaultConfig)
                .withInitialCacheConfigurations(cacheConfigurations)
                .build();
    }

    @Bean
    @ConditionalOnProperty(name = "spring.cache.type", havingValue = "simple", matchIfMissing = true)
    public CacheManager inMemoryCacheManager() {
        return createInMemoryCacheManager(System::currentTimeMillis);
    }

    public static CacheManager createInMemoryCacheManager(LongSupplier clock) {
        return new TtlInMemoryCacheManager(clock);
    }

    @Override
    public CacheErrorHandler errorHandler() {
        return new CacheErrorHandler() {
            @Override
            public void handleCacheGetError(RuntimeException exception, Cache cache, Object key) {
                logger.warn("Cache GET failed for cache '{}' key '{}'; falling back to DB: {}",
                        cache.getName(), key, exception.getMessage());
            }

            @Override
            public void handleCachePutError(RuntimeException exception, Cache cache, Object key, Object value) {
                logger.warn("Cache PUT failed for cache '{}' key '{}': {}",
                        cache.getName(), key, exception.getMessage());
            }

            @Override
            public void handleCacheEvictError(RuntimeException exception, Cache cache, Object key) {
                logger.warn("Cache EVICT failed for cache '{}' key '{}': {}",
                        cache.getName(), key, exception.getMessage());
            }

            @Override
            public void handleCacheClearError(RuntimeException exception, Cache cache) {
                logger.warn("Cache CLEAR failed for cache '{}': {}",
                        cache.getName(), exception.getMessage());
            }
        };
    }

    /**
     * Pre-registers configured caches with per-cache TTLs and lazily supplies
     * bounded 10-minute TTL caches for any dynamic cache names.
     */
    static final class TtlInMemoryCacheManager extends AbstractCacheManager {

        private final LongSupplier clock;

        TtlInMemoryCacheManager(LongSupplier clock) {
            this.clock = clock;
            initializeCaches();
        }

        @Override
        protected Collection<? extends Cache> loadCaches() {
            return CACHE_TTLS.entrySet().stream()
                    .map(entry -> new TtlInMemoryCache(entry.getKey(), entry.getValue(), clock))
                    .toList();
        }

        @Override
        protected Cache getMissingCache(String name) {
            Duration ttl = CACHE_TTLS.getOrDefault(name, DEFAULT_TTL);
            return new TtlInMemoryCache(name, ttl, clock);
        }
    }

    /**
     * Thread-safe, bounded JVM cache enforcing TTL expiration on lookup and insert.
     */
    static final class TtlInMemoryCache extends AbstractValueAdaptingCache {

        private static final int MAX_ENTRIES = 1000;

        private final String name;
        private final long ttlMillis;
        private final LongSupplier clock;
        private final ConcurrentMap<Object, CacheEntry> store = new ConcurrentHashMap<>();

        TtlInMemoryCache(String name, Duration ttl, LongSupplier clock) {
            super(false);
            this.name = name;
            this.ttlMillis = ttl.toMillis();
            this.clock = clock;
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public Object getNativeCache() {
            return store;
        }

        @Override
        protected Object lookup(Object key) {
            CacheEntry entry = store.get(key);
            if (entry == null) {
                return null;
            }
            if (clock.getAsLong() >= entry.expiresAtMs) {
                store.remove(key, entry);
                return null;
            }
            return entry.value;
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> T get(Object key, Callable<T> valueLoader) {
            Object existing = lookup(key);
            if (existing != null) {
                return (T) fromStoreValue(existing);
            }
            synchronized (this) {
                existing = lookup(key);
                if (existing != null) {
                    return (T) fromStoreValue(existing);
                }
                T value;
                try {
                    value = valueLoader.call();
                } catch (Throwable ex) {
                    throw new ValueRetrievalException(key, valueLoader, ex);
                }
                put(key, value);
                return value;
            }
        }

        @Override
        public void put(Object key, Object value) {
            Object storeValue = toStoreValue(value);
            long now = clock.getAsLong();
            if (store.size() >= MAX_ENTRIES && !store.containsKey(key)) {
                store.entrySet().removeIf(entry -> now >= entry.getValue().expiresAtMs);
                if (store.size() >= MAX_ENTRIES) {
                    Iterator<Object> it = store.keySet().iterator();
                    if (it.hasNext()) {
                        store.remove(it.next());
                    }
                }
            }
            store.put(key, new CacheEntry(storeValue, now + ttlMillis));
        }

        @Override
        public ValueWrapper putIfAbsent(Object key, Object value) {
            Object storeValue = toStoreValue(value);
            long now = clock.getAsLong();
            while (true) {
                CacheEntry existing = store.get(key);
                if (existing != null) {
                    if (now < existing.expiresAtMs) {
                        return new SimpleValueWrapper(fromStoreValue(existing.value));
                    }
                    store.remove(key, existing);
                }
                CacheEntry inserted = store.putIfAbsent(key, new CacheEntry(storeValue, now + ttlMillis));
                if (inserted == null) {
                    return null;
                }
            }
        }

        @Override
        public void evict(Object key) {
            store.remove(key);
        }

        @Override
        public void clear() {
            store.clear();
        }

        private static final class CacheEntry {
            private final Object value;
            private final long expiresAtMs;

            private CacheEntry(Object value, long expiresAtMs) {
                this.value = value;
                this.expiresAtMs = expiresAtMs;
            }
        }
    }
}
