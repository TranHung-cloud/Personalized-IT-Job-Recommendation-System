package com.itjobrecommendation.backend.cache;

import java.time.Duration;
import java.util.Collection;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.transaction.TransactionAwareCacheDecorator;

/** Synchronous cache fallback and recovery for this backend instance. */
public final class FailOpenCacheManager implements CacheManager {

    private final CacheManager delegate;
    private final long retryDelayNanos;
    private final ConcurrentMap<String, Cache> caches = new ConcurrentHashMap<>();

    public FailOpenCacheManager(CacheManager delegate, Duration retryDelay) {
        this.delegate = Objects.requireNonNull(delegate);
        if (retryDelay.isNegative() || retryDelay.isZero()) {
            throw new IllegalArgumentException("Cache retry delay must be positive");
        }
        this.retryDelayNanos = retryDelay.toNanos();
    }

    @Override
    public Cache getCache(String name) {
        return caches.computeIfAbsent(name, cacheName -> {
            Cache target = delegate.getCache(cacheName);
            if (target == null) {
                return null;
            }
            return new TransactionAwareCacheDecorator(new FailOpenCache(target, retryDelayNanos));
        });
    }

    @Override
    public Collection<String> getCacheNames() {
        return delegate.getCacheNames();
    }

    private static final class FailOpenCache implements Cache {
        private static final Logger log = LoggerFactory.getLogger(FailOpenCache.class);

        private final Cache delegate;
        private final long retryDelayNanos;
        // Also discard a previous process's cache on first access: its failed
        // invalidations cannot be recovered from this process's memory.
        private boolean recoveryRequired = true;
        private boolean unavailable;
        private long retryAt;

        private FailOpenCache(Cache delegate, long retryDelayNanos) {
            this.delegate = delegate;
            this.retryDelayNanos = retryDelayNanos;
        }

        @Override
        public String getName() {
            return delegate.getName();
        }

        @Override
        public Object getNativeCache() {
            return delegate.getNativeCache();
        }

        @Override
        public ValueWrapper get(Object key) {
            return attempt("get", null, () -> delegate.get(key));
        }

        @Override
        public <T> T get(Object key, Class<T> type) {
            ValueWrapper cached = get(key);
            Object value = cached == null ? null : cached.get();
            if (type != null && value != null && !type.isInstance(value)) {
                throw new IllegalStateException("Cached value has the wrong type for cache " + getName());
            }
            @SuppressWarnings("unchecked")
            T result = (T) value;
            return result;
        }

        @Override
        public synchronized <T> T get(Object key, Callable<T> valueLoader) {
            ValueWrapper cached = get(key);
            if (cached != null) {
                @SuppressWarnings("unchecked")
                T value = (T) cached.get();
                return value;
            }
            T value;
            try {
                value = valueLoader.call();
            } catch (Exception exception) {
                // A repository/loader failure is not a Redis failure.
                throw new ValueRetrievalException(key, valueLoader, exception);
            }
            put(key, value);
            return value;
        }

        @Override
        public void put(Object key, Object value) {
            attempt("put", null, () -> {
                delegate.put(key, value);
                return null;
            });
        }

        @Override
        public ValueWrapper putIfAbsent(Object key, Object value) {
            return attempt("putIfAbsent", null, () -> delegate.putIfAbsent(key, value));
        }

        @Override
        public void evict(Object key) {
            attempt("evict", null, () -> {
                delegate.evict(key);
                return null;
            });
        }

        @Override
        public boolean evictIfPresent(Object key) {
            return attempt("evictIfPresent", false, () -> delegate.evictIfPresent(key));
        }

        @Override
        public void clear() {
            attempt("clear", null, () -> {
                delegate.clear();
                return null;
            });
        }

        @Override
        public boolean invalidate() {
            return attempt("invalidate", false, delegate::invalidate);
        }

        private synchronized <T> T attempt(String operation, T fallback, Supplier<T> action) {
            if (unavailable && System.nanoTime() - retryAt < 0) {
                return fallback;
            }
            try {
                if (recoveryRequired) {
                    // Only clear this named cache, never FLUSHDB/FLUSHALL. A
                    // failed eviction may have left old entries on Redis.
                    delegate.clear();
                    recoveryRequired = false;
                }
                T result = action.get();
                if (unavailable) {
                    log.info("Redis cache '{}' recovered after invalidating old entries", getName());
                }
                unavailable = false;
                return result;
            } catch (RuntimeException exception) {
                recoveryRequired = true;
                unavailable = true;
                retryAt = System.nanoTime() + retryDelayNanos;
                log.warn("Redis cache '{}' failed during {}; bypassing cache for {} ms: {}",
                        getName(), operation, Duration.ofNanos(retryDelayNanos).toMillis(), exception.toString());
                return fallback;
            }
        }
    }
}
