package it.sgamo.mcache.autoconfigure;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cache.CacheManager;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.annotation.Bean;

/**
 * Auto-configuration that registers an in-memory {@link ConcurrentMapCacheManager} when no other
 * {@link CacheManager} has been defined.
 *
 * <p>It runs after {@link MCacheRedisAutoConfiguration} and after Spring Boot's own cache
 * auto-configuration, so it only applies when neither of them, nor the application, registered a
 * cache manager. Typical cases:
 * <ul>
 *   <li>Redis is not on the classpath (tests, local development, services without distributed cache)</li>
 *   <li>Redis is on the classpath but there is no {@code RedisConnectionFactory} bean or no Jackson 3</li>
 * </ul>
 */
@AutoConfiguration(
        after = MCacheRedisAutoConfiguration.class,
        afterName = "org.springframework.boot.cache.autoconfigure.CacheAutoConfiguration")
@ConditionalOnBooleanProperty(name = "mcache.enabled", matchIfMissing = true)
@EnableConfigurationProperties(MCacheProperties.class)
@Slf4j
public class MCacheInMemoryAutoConfiguration {

    /**
     * Registers the in-memory cache manager.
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
    public CacheManager concurrentMapCacheManager(MCacheProperties cacheProperties) {
        log.info("No Redis cache manager available — using ConcurrentMapCacheManager (in-memory fallback)");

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
