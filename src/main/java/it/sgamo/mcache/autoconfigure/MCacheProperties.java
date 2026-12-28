package it.sgamo.mcache.autoconfigure;

import lombok.Data;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.NestedConfigurationProperty;
import org.springframework.boot.convert.DurationUnit;

import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Configuration properties for the cache starter.
 *
 * <p>All properties are bound from the {@code mcache} prefix in
 * {@code application.properties} (or {@code application.yml}).
 *
 * <h2>Minimal configuration</h2>
 * <pre>{@code
 * # application.properties
 * mcache.default-ttl=1h
 * }</pre>
 *
 * <h2>Full configuration example</h2>
 * <pre>{@code
 * mcache.tenant-aware=true
 * mcache.default-ttl=7d
 *
 * # Per-cache TTL: the map key is the cache name
 * mcache.caches.products.ttl=30m
 * mcache.caches.auth.ttl=1m
 * }</pre>
 *
 * <p>Durations accept Spring Boot's format ({@code 30s}, {@code 15m}, {@code 2h}, {@code 7d});
 * a plain number is read as minutes. {@code 0} means "never expire" on Redis. Negative values
 * are rejected at startup.
 *
 * <p>When Redis is on the classpath a {@code RedisCacheManager} is configured
 * using these properties. When Redis is absent, a {@code ConcurrentMapCacheManager}
 * is used as a fallback (useful for tests and local development).
 */
@Data
@ConfigurationProperties(prefix = "mcache")
public class MCacheProperties implements InitializingBean {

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
     * Default TTL applied to every cache without an entry in {@link #caches}.
     * A plain number is read as minutes; {@code 0} means "never expire" on Redis.
     *
     * <p>Default: {@code 1h}
     */
    @DurationUnit(ChronoUnit.MINUTES)
    private Duration defaultTtl = Duration.ofHours(1);

    /**
     * Per-cache settings, keyed by cache name (the name used in {@code @Cacheable}).
     * Caches without an entry use {@link #defaultTtl}.
     */
    private Map<String, MCacheSpec> caches = new LinkedHashMap<>();

    /**
     * Redis-specific settings ({@code mcache.redis.*}).
     */
    @NestedConfigurationProperty
    private MCacheRedisProperties redis = new MCacheRedisProperties();

    /**
     * Validates the bound values, failing startup with a message that names the offending property.
     *
     * @throws IllegalArgumentException if a TTL is negative or a cache name is blank
     */
    @Override
    public void afterPropertiesSet() {
        requireNonNegative("mcache.default-ttl", defaultTtl);
        caches.forEach((name, spec) -> {
            if (name.isBlank()) {
                throw new IllegalArgumentException("mcache.caches contains an entry with a blank cache name");
            }
            if (spec != null && spec.getTtl() != null) {
                requireNonNegative("mcache.caches." + name + ".ttl", spec.getTtl());
            }
        });
    }

    /**
     * Returns the TTL of the given cache: its own one when configured, otherwise {@link #defaultTtl}.
     *
     * @param cacheName the cache name
     * @return the effective TTL
     */
    public Duration ttlFor(String cacheName) {
        var spec = caches.get(cacheName);
        return spec != null && spec.getTtl() != null ? spec.getTtl() : defaultTtl;
    }

    private static void requireNonNegative(String property, Duration value) {
        if (value == null) {
            throw new IllegalArgumentException(property + " must be set");
        }
        if (value.isNegative()) {
            throw new IllegalArgumentException(property + " must not be negative (was " + value + ")");
        }
    }
}
