package it.sgamo.mcache.autoconfigure;

import it.sgamo.mcache.handler.LoggingCacheErrorHandler;
import it.sgamo.mcache.keygen.NoOpTenantKeyResolver;
import it.sgamo.mcache.keygen.TenantAwareKeyGenerator;
import it.sgamo.mcache.keygen.TenantKeyResolver;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingClass;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.cache.interceptor.KeyGenerator;
import org.springframework.context.annotation.Bean;

/**
 * Main auto-configuration class for the cache starter.
 *
 * <p>This class is the entry point for the library. It is loaded automatically
 * by Spring Boot via the
 * {@code META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports}
 * file, so no additional annotations are needed in the consuming application.
 *
 * <h2>What this class does</h2>
 * <ol>
 *   <li>Enables Spring's caching support ({@code @EnableCaching})</li>
 *   <li>Binds {@link MCacheProperties} from the {@code mcache.*} namespace</li>
 *   <li>Registers the {@link TenantAwareKeyGenerator} bean
 *       (name: {@code "cacheKeyGenerator"})</li>
 *   <li>Registers a {@link NoOpTenantKeyResolver} fallback when no custom resolver
 *       is present in the application context</li>
 *   <li>Installs {@link LoggingCacheErrorHandler} as the active error handler via
 *       {@link CachingConfigurer}</li>
 *   <li>Registers a {@link ConcurrentMapCacheManager} fallback when
 *       {@code spring-data-redis} is NOT on the classpath (useful for tests and
 *       local development without Redis)</li>
 * </ol>
 *
 * <h2>Ordering with {@link MCacheRedisAutoConfiguration}</h2>
 * <p>When Redis IS on the classpath, {@link MCacheRedisAutoConfiguration} registers
 * the {@link CacheManager} bean first. The in-memory fallback in this class is
 * guarded by {@code @ConditionalOnMissingBean(CacheManager.class)} and
 * {@code @ConditionalOnMissingClass} so only one cache manager is ever registered.
 *
 * <h2>Minimal consumer setup</h2>
 * <pre>{@code
 * // Nothing needed — just add the dependency to pom.xml
 * // Optionally, implement TenantKeyResolver to enable multi-tenant key prefixing
 * }</pre>
 *
 * @see MCacheProperties
 * @see TenantKeyResolver
 * @see MCacheRedisAutoConfiguration
 * @see LoggingCacheErrorHandler
 */
@AutoConfiguration
@EnableCaching
@EnableConfigurationProperties(MCacheProperties.class)
@Slf4j
public class MCacheAutoConfiguration implements CachingConfigurer {

    private final CacheErrorHandler cacheErrorHandler;

    public MCacheAutoConfiguration(CacheErrorHandler cacheErrorHandler) {
        this.cacheErrorHandler = cacheErrorHandler;
    }

    // -------------------------------------------------------------------------
    // TenantKeyResolver — fallback (NoOp) when no custom bean is provided
    // -------------------------------------------------------------------------

    /**
     * Registers the no-op {@link TenantKeyResolver} when the consuming application
     * has not provided its own implementation.
     *
     * <p>With this bean active, cache keys will have no tenant prefix:
     * <pre>{@code findProducts/books}</pre>
     *
     * <p>To enable tenant-prefixed keys, define your own bean:
     * <pre>{@code
     * @Component
     * public class MyResolver implements TenantKeyResolver {
     *     public String resolveTenantKey() { return tenantContext.currentTenantId(); }
     * }
     * }</pre>
     *
     * @return a {@link NoOpTenantKeyResolver} instance
     */
    @Bean
    @ConditionalOnMissingBean(TenantKeyResolver.class)
    public TenantKeyResolver noOpTenantKeyResolver() {
        log.debug("No TenantKeyResolver found — registering NoOpTenantKeyResolver");
        return new NoOpTenantKeyResolver();
    }

    // -------------------------------------------------------------------------
    // KeyGenerator
    // -------------------------------------------------------------------------

    /**
     * Registers the {@link TenantAwareKeyGenerator} with the bean name
     * {@code "cacheKeyGenerator"}.
     *
     * <p>Reference this name in {@code @Cacheable} annotations:
     * <pre>{@code
     * @Cacheable(value = "defaultCache", keyGenerator = "cacheKeyGenerator")
     * public List<ProductDto> findProducts(String category) { ... }
     * }</pre>
     *
     * <p>The tenant prefix is applied only when {@code mcache.tenant-aware=true}. Enabling it
     * without a custom {@link TenantKeyResolver} bean logs a warning, because the no-op resolver
     * never produces a prefix.
     *
     * @param tenantKeyResolver the resolver to use (either a custom one or the NoOp fallback)
     * @param cacheProperties   the cache properties ({@code mcache.tenant-aware})
     * @return a configured {@link TenantAwareKeyGenerator}
     */
    @Bean("cacheKeyGenerator")
    @ConditionalOnMissingBean(KeyGenerator.class)
    public KeyGenerator cacheKeyGenerator(TenantKeyResolver tenantKeyResolver, MCacheProperties cacheProperties) {
        var tenantAware = cacheProperties.isTenantAware();
        if (tenantAware && tenantKeyResolver instanceof NoOpTenantKeyResolver) {
            log.warn("mcache.tenant-aware is enabled but no TenantKeyResolver bean is defined: cache keys will have no tenant prefix");
        }
        log.debug("Registering TenantAwareKeyGenerator (tenant-aware: {})", tenantAware);
        return new TenantAwareKeyGenerator(tenantKeyResolver, tenantAware);
    }

    // -------------------------------------------------------------------------
    // CachingConfigurer — wires the active CacheErrorHandler
    // -------------------------------------------------------------------------

    /**
     * Wires the active {@link CacheErrorHandler} (default or consumer-provided)
     * into Spring's cache infrastructure via the {@link CachingConfigurer} contract.
     *
     * <p>The bean is registered by {@link MCacheErrorHandlerAutoConfiguration},
     * which runs before this class. Consumers override it by declaring their own
     * {@code CacheErrorHandler} bean.
     *
     * @return the active error handler
     */
    @Override
    public CacheErrorHandler errorHandler() {
        return cacheErrorHandler;
    }

    // -------------------------------------------------------------------------
    // Fallback CacheManager (in-memory, no Redis)
    // -------------------------------------------------------------------------

    /**
     * Registers an in-memory {@link ConcurrentMapCacheManager} when Redis is NOT
     * on the classpath.
     *
     * <p>This fallback is active only when:
     * <ul>
     *   <li>The class {@code org.springframework.data.redis.cache.RedisCacheManager}
     *       is absent (i.e. {@code spring-data-redis} is not a dependency)</li>
     *   <li>No other {@link CacheManager} bean is already registered</li>
     * </ul>
     *
     * <p>Typical use-cases for the fallback:
     * <ul>
     *   <li>Unit and integration tests (no Redis server available)</li>
     *   <li>Local development without Docker</li>
     *   <li>Microservices that do not need distributed caching</li>
     * </ul>
     *
     * <p>The manager stays in <em>dynamic</em> mode: any cache name used by an
     * annotation is created on first use. Caches listed in {@code mcache.caches}
     * are created eagerly at startup so they are visible immediately.
     *
     * <p><strong>Note:</strong> the in-memory cache ignores every TTL setting and
     * has no eviction. It is not suitable for production use with high-memory workloads.
     *
     * @param cacheProperties the cache properties (used to pre-create the configured caches)
     * @return a dynamic {@link ConcurrentMapCacheManager}
     */
    @Bean
    @ConditionalOnMissingBean(CacheManager.class)
    @ConditionalOnMissingClass("org.springframework.data.redis.cache.RedisCacheManager")
    public CacheManager concurrentMapCacheManager(MCacheProperties cacheProperties) {
        log.info("Redis not on classpath — using ConcurrentMapCacheManager (in-memory fallback)");

        // The no-arg constructor keeps the manager dynamic. Passing cache names (even an
        // empty array) would switch it to static mode, where unknown names return null.
        var manager = new ConcurrentMapCacheManager();

        // Null values are not stored, consistently with the Redis cache manager
        manager.setAllowNullValues(false);

        // getCache() on a dynamic manager creates the cache, so the configured ones exist at startup
        cacheProperties.getCaches().stream()
                .map(MCacheSpec::getName)
                .forEach(manager::getCache);

        return manager;
    }
}
