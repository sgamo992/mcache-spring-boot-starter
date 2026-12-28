package it.sgamo.mcache.autoconfigure;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.cache.autoconfigure.CacheAutoConfiguration;
import org.springframework.boot.cache.autoconfigure.RedisCacheManagerBuilderCustomizer;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.cache.CacheManager;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.cache.transaction.TransactionAwareCacheDecorator;
import org.springframework.data.redis.cache.RedisCache;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * Verifies the activation conditions, the ordering and the resulting configuration of
 * {@link MCacheRedisAutoConfiguration}.
 */
class MCacheRedisAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    MCacheAutoConfiguration.class,
                    MCacheRedisAutoConfiguration.class,
                    MCacheInMemoryAutoConfiguration.class));

    private final ApplicationContextRunner withConnectionFactory = contextRunner
            .withBean(RedisConnectionFactory.class, () -> mock(RedisConnectionFactory.class));

    @Test
    void redisOnClasspathWithoutConnectionFactory_fallsBackToInMemory() {
        contextRunner.run(ctx -> {
            assertThat(ctx).hasNotFailed();
            assertThat(ctx.getBean(CacheManager.class)).isInstanceOf(ConcurrentMapCacheManager.class);
        });
    }

    @Test
    void withoutJackson_fallsBackToInMemoryWithoutErrors() {
        withConnectionFactory
                .withClassLoader(new FilteredClassLoader("tools.jackson"))
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();
                    assertThat(ctx.getBean(CacheManager.class)).isInstanceOf(ConcurrentMapCacheManager.class);
                });
    }

    @Test
    void withConnectionFactory_registersRedisCacheManager() {
        withConnectionFactory.run(ctx -> assertThat(ctx.getBean(CacheManager.class)).isInstanceOf(RedisCacheManager.class));
    }

    @Test
    void withSpringBootCacheAutoConfiguration_libraryRedisCacheManagerWins() {
        withConnectionFactory
                .withConfiguration(AutoConfigurations.of(CacheAutoConfiguration.class))
                .withPropertyValues("mcache.default-ttl=7m")
                .run(ctx -> {
                    assertThat(ctx).hasSingleBean(CacheManager.class);
                    var manager = ctx.getBean(RedisCacheManager.class);
                    assertThat(ttlOf(manager, "any")).isEqualTo(Duration.ofMinutes(7));
                });
    }

    @Test
    void defaultTtl_isAppliedToUndeclaredCaches() {
        withConnectionFactory
                .withPropertyValues("mcache.default-ttl=2h")
                .run(ctx -> assertThat(ttlOf(ctx.getBean(RedisCacheManager.class), "undeclared"))
                        .isEqualTo(Duration.ofHours(2)));
    }

    @Test
    void zeroTtl_meansEntriesNeverExpire() {
        withConnectionFactory
                .withPropertyValues("mcache.default-ttl=0")
                .run(ctx -> assertThat(ttlOf(ctx.getBean(RedisCacheManager.class), "undeclared")).isZero());
    }

    @Test
    void perCacheTtl_overridesTheDefault() {
        withConnectionFactory
                .withPropertyValues(
                        "mcache.default-ttl=10m",
                        "mcache.caches.products.ttl=5m")
                .run(ctx -> {
                    var manager = ctx.getBean(RedisCacheManager.class);
                    assertThat(ttlOf(manager, "products")).isEqualTo(Duration.ofMinutes(5));
                    assertThat(ttlOf(manager, "categories")).isEqualTo(Duration.ofMinutes(10));
                });
    }

    @Test
    void keyPrefix_usesASingleColon() {
        withConnectionFactory.run(ctx -> assertThat(configOf(ctx.getBean(RedisCacheManager.class), "products")
                .getKeyPrefixFor("products")).isEqualTo("products:"));
    }

    @Test
    void transactionAware_isDisabledByDefault() {
        withConnectionFactory.run(ctx -> assertThat(ctx.getBean(RedisCacheManager.class).isTransactionAware()).isFalse());
    }

    @Test
    void transactionAware_canBeEnabled() {
        withConnectionFactory
                .withPropertyValues("mcache.redis.transaction-aware=true")
                .run(ctx -> assertThat(ctx.getBean(RedisCacheManager.class).isTransactionAware()).isTrue());
    }

    @Test
    void builderCustomizers_areApplied() {
        RedisCacheManagerBuilderCustomizer customizer = builder -> builder.withCacheConfiguration(
                "fromCustomizer", RedisCacheConfiguration.defaultCacheConfig().entryTtl(Duration.ofSeconds(30)));
        withConnectionFactory
                .withBean(RedisCacheManagerBuilderCustomizer.class, () -> customizer)
                .run(ctx -> assertThat(ttlOf(ctx.getBean(RedisCacheManager.class), "fromCustomizer"))
                        .isEqualTo(Duration.ofSeconds(30)));
    }

    /**
     * Reads the configuration of a cache, unwrapping the transaction-aware decorator if present
     * ({@code RedisCacheManager#getCacheConfigurations()} cannot be used with transaction-aware managers).
     */
    private static RedisCacheConfiguration configOf(RedisCacheManager manager, String cacheName) {
        var cache = manager.getCache(cacheName);
        if (cache instanceof TransactionAwareCacheDecorator decorator) {
            cache = decorator.getTargetCache();
        }
        return ((RedisCache) cache).getCacheConfiguration();
    }

    private static Duration ttlOf(RedisCacheManager manager, String cacheName) {
        return configOf(manager, cacheName).getTtlFunction().getTimeToLive("key", "value");
    }
}
