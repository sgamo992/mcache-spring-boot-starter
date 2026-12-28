package it.sgamo.mcache.autoconfigure;

import it.sgamo.mcache.redis.MCacheRedisSerializerFactory;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.RedisSerializer;
import org.springframework.data.redis.serializer.StringRedisSerializer;
import tools.jackson.databind.JacksonModule;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

/**
 * Auto-configuration that sets up a Redis-backed {@link CacheManager} using
 * the cache properties.
 *
 * <h2>Activation conditions</h2>
 * <p>This configuration applies only when all of the following are true:
 * <ol>
 *   <li>{@code spring-data-redis} and Jackson 3 are on the classpath</li>
 *   <li>a {@link RedisConnectionFactory} bean exists (normally created by Spring Boot's
 *       Redis auto-configuration, which runs first)</li>
 *   <li>no other {@link CacheManager} bean has already been defined</li>
 * </ol>
 * <p>It runs before Spring Boot's own cache auto-configuration, so the library's
 * {@link RedisCacheManager} takes precedence over Boot's default one. When it does not apply,
 * {@link MCacheInMemoryAutoConfiguration} provides an in-memory fallback.
 *
 * <h2>What it configures</h2>
 * <ul>
 *   <li>A {@link RedisCacheManager} wired to the application's
 *       {@link RedisConnectionFactory} (auto-configured by Spring Boot from
 *       {@code spring.data.redis.*} properties)</li>
 *   <li>Per-cache TTLs from {@code mcache.caches} ({@link MCacheProperties})</li>
 *   <li>A default TTL from {@code mcache.default-ttl-minutes} ({@link MCacheProperties})</li>
 *   <li>JSON value serialization built by {@link MCacheRedisSerializerFactory}: types are
 *       preserved and deserialization is limited to {@code mcache.redis.allowed-packages}.
 *       Replace it by declaring a {@code RedisSerializer<Object>} bean named
 *       {@value #VALUE_SERIALIZER_BEAN_NAME}</li>
 *   <li>String key serialization via {@link StringRedisSerializer}</li>
 *   <li>Transaction awareness from {@code mcache.redis.transaction-aware} (off by default)</li>
 *   <li>Every {@code RedisCacheManagerBuilderCustomizer} bean of the application, applied last,
 *       when {@code spring-boot-cache} is on the classpath</li>
 * </ul>
 *
 * <h2>Redis connection properties</h2>
 * <p>The connection factory itself is provided by Spring Boot auto-configuration.
 * Configure the connection via standard Spring Boot properties:
 * <pre>{@code
 * spring.data.redis.host=localhost
 * spring.data.redis.port=6379
 * spring.data.redis.database=0
 * spring.data.redis.timeout=1000
 * spring.data.redis.password=secret   # optional
 * }</pre>
 *
 * @see MCacheProperties
 * @see MCacheAutoConfiguration
 */
@AutoConfiguration(
        afterName = "org.springframework.boot.data.redis.autoconfigure.DataRedisAutoConfiguration",
        beforeName = "org.springframework.boot.cache.autoconfigure.CacheAutoConfiguration")
@ConditionalOnClass(name = {
        "org.springframework.data.redis.connection.RedisConnectionFactory",
        "org.springframework.data.redis.cache.RedisCacheManager",
        "tools.jackson.databind.ObjectMapper"})
@ConditionalOnBooleanProperty(name = "mcache.enabled", matchIfMissing = true)
@ConditionalOnBean(RedisConnectionFactory.class)
@EnableConfigurationProperties(MCacheProperties.class)
@Slf4j
public class MCacheRedisAutoConfiguration {

    /**
     * Name of the {@code RedisSerializer<Object>} bean used for cache values.
     */
    public static final String VALUE_SERIALIZER_BEAN_NAME = "mcacheRedisValueSerializer";

    /**
     * Registers the JSON serializer used for cache values.
     *
     * <p>Every {@link JacksonModule} bean in the context is registered on the serializer's
     * dedicated mapper. When {@code mcache.redis.allowed-packages} is empty every class can
     * be deserialized and a warning is logged.
     *
     * @param cacheProperties the cache configuration properties
     * @param modules         the Jackson modules available in the context
     * @return the value serializer
     */
    @Bean(VALUE_SERIALIZER_BEAN_NAME)
    @ConditionalOnMissingBean(name = VALUE_SERIALIZER_BEAN_NAME)
    public RedisSerializer<Object> mcacheRedisValueSerializer(MCacheProperties cacheProperties,
                                                              ObjectProvider<JacksonModule> modules) {
        var allowedPackages = cacheProperties.getRedis().getAllowedPackages();
        if (allowedPackages.isEmpty()) {
            log.warn("mcache.redis.allowed-packages is empty: any class can be deserialized from the cache. "
                    + "Set it to the packages of your cached types.");
        }
        return MCacheRedisSerializerFactory.create(allowedPackages, modules.orderedStream().toList());
    }

    /**
     * Builds and registers a {@link RedisCacheManager} configured from {@link MCacheProperties}.
     *
     * <p>The method:
     * <ol>
     *   <li>Builds a <em>default</em> {@link RedisCacheConfiguration} using
     *       {@code mcache.default-ttl-minutes} ({@link MCacheProperties}), JSON value serializer
     *       and String key serializer</li>
     *   <li>Iterates over {@code mcache.caches} ({@link MCacheProperties}) to build per-cache
     *       TTL overrides</li>
     *   <li>Applies the application's {@code RedisCacheManagerBuilderCustomizer} beans</li>
     *   <li>Assembles the final {@link RedisCacheManager} via its builder</li>
     * </ol>
     *
     * @param connectionFactory the Redis connection factory provided by Spring Boot
     * @param cacheProperties   the cache configuration properties
     * @param valueSerializer   the serializer for cache values
     * @param beanFactory       the bean factory, used to look up builder customizers
     * @return a fully configured {@link RedisCacheManager}
     */
    @Bean
    @ConditionalOnMissingBean(CacheManager.class)
    public CacheManager redisCacheManager(RedisConnectionFactory connectionFactory,
                                          MCacheProperties cacheProperties,
                                          @Qualifier(VALUE_SERIALIZER_BEAN_NAME) RedisSerializer<Object> valueSerializer,
                                          ListableBeanFactory beanFactory) {

        log.info("Configuring RedisCacheManager (default TTL: {} min)",
                cacheProperties.getDefaultTtlMinutes());

        // --- Default cache configuration applied to all caches unless overridden ---
        RedisCacheConfiguration defaultConfig = RedisCacheConfiguration.defaultCacheConfig()
                // Disable caching of null values — prevents accidental null propagation
                .disableCachingNullValues()
                // Override Spring's default "{cacheName}::" prefix with a single colon "{cacheName}:".
                // The double colon causes Redis GUI tools (e.g. RedisInsight) to render a phantom
                // empty folder because they split on ":" and the double colon produces an empty segment.
                .computePrefixWith(cacheName -> cacheName + ":")
                // Keys are plain strings (human-readable in Redis CLI)
                .serializeKeysWith(
                        RedisSerializationContext.SerializationPair.fromSerializer(new StringRedisSerializer()))
                // Values are serialized as JSON
                .serializeValuesWith(
                        RedisSerializationContext.SerializationPair.fromSerializer(valueSerializer))
                // Apply the global default TTL
                .entryTtl(Duration.ofMinutes(cacheProperties.getDefaultTtlMinutes()));

        // --- Per-cache TTL overrides ---
        // Each entry in mcache.caches[] can override the TTL for a specific cache name.
        Map<String, RedisCacheConfiguration> cacheConfigs = new HashMap<>();

        for (MCacheSpec spec : cacheProperties.getCaches()) {
            // Fall back to defaultTtlMinutes when ttlMinutes is not set on the spec
            long ttl = (spec.getTtlMinutes() != null)
                    ? spec.getTtlMinutes()
                    : cacheProperties.getDefaultTtlMinutes();

            log.debug("Registering cache '{}' with TTL {} min", spec.getName(), ttl);

            cacheConfigs.put(spec.getName(), defaultConfig.entryTtl(Duration.ofMinutes(ttl)));
        }

        // --- Assemble the RedisCacheManager ---
        var builder = RedisCacheManager.builder(connectionFactory)
                .cacheDefaults(defaultConfig)
                .withInitialCacheConfigurations(cacheConfigs);

        // Optionally defer cache puts and evictions until the surrounding transaction commits
        if (cacheProperties.getRedis().isTransactionAware()) {
            builder.transactionAware();
        }

        // Application customizers run last, so they can override any of the settings above
        if (MCacheRedisBuilderCustomizers.isAvailable(getClass().getClassLoader())) {
            MCacheRedisBuilderCustomizers.apply(beanFactory, builder);
        }
        return builder.build();
    }
}
