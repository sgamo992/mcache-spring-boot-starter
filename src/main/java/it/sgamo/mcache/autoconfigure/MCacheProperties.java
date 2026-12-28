package it.sgamo.mcache.autoconfigure;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/**
 * Configuration properties for the cache starter.
 *
 * <p>All properties are bound from the {@code mcache} prefix in
 * {@code application.properties} (or {@code application.yml}).
 *
 * <h2>Minimal configuration</h2>
 * <pre>{@code
 * # application.properties
 * mcache.default-ttl-minutes=60
 * }</pre>
 *
 * <h2>Full configuration example</h2>
 * <pre>{@code
 * mcache.tenant-aware=true
 * mcache.default-ttl-minutes=10080
 *
 * # Named cache with custom TTL
 * mcache.caches[0].name=defaultCache
 * mcache.caches[0].ttl-minutes=10080
 *
 * # Auth cache expires much faster
 * mcache.caches[1].name=authCache
 * mcache.caches[1].ttl-minutes=1
 * }</pre>
 *
 * <p>When Redis is on the classpath a {@code RedisCacheManager} is configured
 * using these properties. When Redis is absent, a {@code ConcurrentMapCacheManager}
 * is used as a fallback (useful for tests and local development).
 */
@Data
@ConfigurationProperties(prefix = "mcache")
public class MCacheProperties {

    /**
     * Whether the library is active. When {@code false} none of its auto-configurations apply:
     * no caching is enabled and no cache manager, key generator or error handler is registered.
     *
     * <p>Default: {@code true}
     */
    private boolean enabled = true;

    /**
     * Whether to prepend the tenant key (resolved by {@link it.sgamo.mcache.keygen.TenantKeyResolver})
     * to every cache key. When {@code false} the resolver is never called.
     *
     * <p>When {@code true} the key format is:
     * <pre>{@code {tenantKey}_{methodName}/{param1}/{param2}/...}</pre>
     *
     * <p>When {@code false} (or when the resolver returns a blank value) the key format is:
     * <pre>{@code {methodName}/{param1}/{param2}/...}</pre>
     *
     * <p>Default: {@code false}
     */
    private boolean tenantAware = false;

    /**
     * Default TTL (in minutes) applied to all caches that do not have an explicit
     * entry in the {@link #caches} list.
     *
     * <p>Default: {@code 60} (1 hour)
     */
    private long defaultTtlMinutes = 60;

    /**
     * Per-cache TTL overrides. Each entry specifies a cache name and the TTL in minutes
     * for that cache. Caches not listed here use {@link #defaultTtlMinutes}.
     */
    private List<MCacheSpec> caches = new ArrayList<>();

    /**
     * Redis-specific settings ({@code mcache.redis.*}).
     */
    private MCacheRedisProperties redis = new MCacheRedisProperties();
}
