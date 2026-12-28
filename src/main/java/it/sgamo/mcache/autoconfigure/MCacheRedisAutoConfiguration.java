package it.sgamo.mcache.autoconfigure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.jsontype.impl.LaissezFaireSubTypeValidator;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.StringRedisSerializer;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

/**
 * Auto-configuration that sets up a Redis-backed {@link CacheManager} using
 * the cache properties.
 *
 * <h2>Activation conditions</h2>
 * <p>This configuration class is only loaded when <em>both</em> of the following
 * are true at runtime:
 * <ol>
 *   <li>{@code spring-data-redis} is present on the classpath
 *       ({@code @ConditionalOnClass(RedisConnectionFactory.class)})</li>
 *   <li>No other {@link CacheManager} bean has already been defined
 *       ({@code @ConditionalOnMissingBean(CacheManager.class)})</li>
 * </ol>
 *
 * <h2>What it configures</h2>
 * <ul>
 *   <li>A {@link RedisCacheManager} wired to the application's
 *       {@link RedisConnectionFactory} (auto-configured by Spring Boot from
 *       {@code spring.data.redis.*} properties)</li>
 *   <li>Per-cache TTLs from {@code mcache.caches} ({@link MCacheProperties})</li>
 *   <li>A default TTL from {@code mcache.default-ttl-minutes} ({@link MCacheProperties})</li>
 *   <li>JSON value serialization via {@link GenericJackson2JsonRedisSerializer}
 *       (safe for polymorphic types)</li>
 *   <li>String key serialization via {@link StringRedisSerializer}</li>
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
@AutoConfiguration
@ConditionalOnClass(RedisConnectionFactory.class)
@EnableConfigurationProperties(MCacheProperties.class)
@Slf4j
public class MCacheRedisAutoConfiguration {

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
     *   <li>Assembles the final {@link RedisCacheManager} via its builder</li>
     * </ol>
     *
     * @param connectionFactory the Redis connection factory provided by Spring Boot
     * @param cacheProperties   the cache configuration properties
     * @return a fully configured {@link RedisCacheManager}
     */
    @Bean
    @ConditionalOnMissingBean(CacheManager.class)
    public CacheManager redisCacheManager(RedisConnectionFactory connectionFactory,
                                          MCacheProperties cacheProperties) {

        log.info("Configuring RedisCacheManager (default TTL: {} min)",
                cacheProperties.getDefaultTtlMinutes());

        // --- Value serializer: JSON (polymorphic-safe) ---
        // GenericJackson2JsonRedisSerializer stores the full Java type name in the JSON
        // so that deserialization works correctly even for interface/abstract return types.
        ObjectMapper objectMapper = new ObjectMapper();
        objectMapper.registerModule(new JavaTimeModule());
        objectMapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        objectMapper.activateDefaultTyping(LaissezFaireSubTypeValidator.instance,
                ObjectMapper.DefaultTyping.NON_FINAL);
        GenericJackson2JsonRedisSerializer jsonSerializer = new GenericJackson2JsonRedisSerializer(objectMapper);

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
                        RedisSerializationContext.SerializationPair.fromSerializer(jsonSerializer))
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
        return RedisCacheManager.builder(connectionFactory)
                .cacheDefaults(defaultConfig)
                .withInitialCacheConfigurations(cacheConfigs)
                // Allow Spring to create caches on-the-fly for names not listed above
                .transactionAware()
                .build();
    }
}
