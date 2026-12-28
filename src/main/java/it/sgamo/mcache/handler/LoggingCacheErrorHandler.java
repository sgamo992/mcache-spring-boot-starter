package it.sgamo.mcache.handler;

import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.Cache;
import org.springframework.cache.interceptor.CacheErrorHandler;

/**
 * A {@link CacheErrorHandler} that logs all cache errors at {@code WARN} level
 * and allows the application to continue normally.
 *
 * <p>By default, Spring's cache abstraction re-throws any exception that occurs
 * during a cache operation, which can crash the application if Redis is temporarily
 * unavailable. This handler prevents that by swallowing cache exceptions and
 * logging a warning instead.
 *
 * <h2>Behaviour per operation</h2>
 * <ul>
 *   <li><b>GET</b> error → treated as a cache miss; the method executes normally</li>
 *   <li><b>PUT</b> error → the return value is lost from the cache, but the caller
 *       still receives it</li>
 *   <li><b>EVICT</b> error → the entry may remain stale, but the application
 *       continues</li>
 *   <li><b>CLEAR</b> error → the cache may not be fully cleared, application
 *       continues</li>
 * </ul>
 *
 * <p>This bean is registered by {@link it.sgamo.mcache.autoconfigure.MCacheAutoConfiguration}
 * and installed through {@link it.sgamo.mcache.autoconfigure.MCacheCachingConfigurer}, unless the
 * application defines its own {@code CacheErrorHandler} or {@code CachingConfigurer}.
 *
 * <h2>Log format</h2>
 * <pre>{@code
 * WARN  LoggingCacheErrorHandler - Cache GET error on cache 'defaultCache' for key 'TENANT_A_findProducts/books': Connection refused
 * }</pre>
 */
@Slf4j
public class LoggingCacheErrorHandler implements CacheErrorHandler {

    /**
     * Handles an exception thrown during a cache {@code GET} operation.
     *
     * <p>The error is logged at WARN level. Spring will treat the result as a cache
     * miss and proceed to invoke the actual method.
     *
     * @param exception the exception thrown by the cache provider
     * @param cache     the cache on which the operation was attempted
     * @param key       the cache key that was being looked up
     */
    @Override
    public void handleCacheGetError(RuntimeException exception, Cache cache, Object key) {
        log.warn("Cache GET error on cache '{}' for key '{}': {}",
                cache.getName(), key, exception.getMessage());
    }

    /**
     * Handles an exception thrown during a cache {@code PUT} operation.
     *
     * <p>The error is logged at WARN level. The method's return value is still
     * returned to the caller, but it will not be stored in the cache.
     *
     * @param exception the exception thrown by the cache provider
     * @param cache     the cache on which the operation was attempted
     * @param key       the cache key that was being written
     * @param value     the value that was being stored
     */
    @Override
    public void handleCachePutError(RuntimeException exception, Cache cache, Object key, Object value) {
        log.warn("Cache PUT error on cache '{}' for key '{}': {}",
                cache.getName(), key, exception.getMessage());
    }

    /**
     * Handles an exception thrown during a cache {@code EVICT} operation.
     *
     * <p>The error is logged at WARN level. The entry may remain in the cache,
     * potentially serving stale data until it expires naturally.
     *
     * @param exception the exception thrown by the cache provider
     * @param cache     the cache on which the operation was attempted
     * @param key       the cache key that was being evicted
     */
    @Override
    public void handleCacheEvictError(RuntimeException exception, Cache cache, Object key) {
        log.warn("Cache EVICT error on cache '{}' for key '{}': {}",
                cache.getName(), key, exception.getMessage());
    }

    /**
     * Handles an exception thrown during a cache {@code CLEAR} operation.
     *
     * <p>The error is logged at WARN level. The cache may not be fully cleared;
     * stale entries may persist until their TTL expires.
     *
     * @param exception the exception thrown by the cache provider
     * @param cache     the cache that was being cleared
     */
    @Override
    public void handleCacheClearError(RuntimeException exception, Cache cache) {
        log.warn("Cache CLEAR error on cache '{}': {}",
                cache.getName(), exception.getMessage());
    }
}
