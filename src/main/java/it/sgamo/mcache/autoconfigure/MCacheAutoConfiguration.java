package it.sgamo.mcache.autoconfigure;

import it.sgamo.mcache.handler.LoggingCacheErrorHandler;
import it.sgamo.mcache.keygen.NoOpTenantKeyResolver;
import it.sgamo.mcache.keygen.TenantAwareKeyGenerator;
import it.sgamo.mcache.keygen.TenantKeyResolver;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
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
 * </ol>
 *
 * <p>The {@link CacheManager} itself is registered by {@link MCacheRedisAutoConfiguration}
 * (Redis) or, when that does not apply, by {@link MCacheInMemoryAutoConfiguration}.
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

    /**
     * Name of the tenant-aware {@link KeyGenerator} bean, to use in
     * {@code @Cacheable(keyGenerator = ...)}. Declaring a bean with this name replaces the default one.
     */
    public static final String KEY_GENERATOR_BEAN_NAME = "cacheKeyGenerator";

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
     * <p>Other {@link KeyGenerator} beans of the application do not affect it: only a bean
     * with the same name replaces it.
     *
     * <p>The tenant prefix is applied only when {@code mcache.tenant-aware=true}. Enabling it
     * without a custom {@link TenantKeyResolver} bean logs a warning, because the no-op resolver
     * never produces a prefix.
     *
     * @param tenantKeyResolver the resolver to use (either a custom one or the NoOp fallback)
     * @param cacheProperties   the cache properties ({@code mcache.tenant-aware})
     * @return a configured {@link TenantAwareKeyGenerator}
     */
    @Bean(KEY_GENERATOR_BEAN_NAME)
    @ConditionalOnMissingBean(name = KEY_GENERATOR_BEAN_NAME)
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
}
