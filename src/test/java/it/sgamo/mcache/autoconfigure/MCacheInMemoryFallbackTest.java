package it.sgamo.mcache.autoconfigure;

import it.sgamo.mcache.support.CountingProductService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.cache.CacheManager;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies the in-memory {@link ConcurrentMapCacheManager} fallback used when Redis is not on the classpath.
 */
class MCacheInMemoryFallbackTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    MCacheErrorHandlerAutoConfiguration.class,
                    MCacheAutoConfiguration.class,
                    MCacheRedisAutoConfiguration.class,
                    MCacheInMemoryAutoConfiguration.class))
            .withClassLoader(new FilteredClassLoader(RedisConnectionFactory.class, RedisCacheManager.class));

    @Test
    void fallback_isConcurrentMapCacheManager() {
        contextRunner.run(ctx -> assertThat(ctx.getBean(CacheManager.class))
                .isInstanceOf(ConcurrentMapCacheManager.class));
    }

    @Test
    void fallback_createsUndeclaredCachesOnDemand() {
        contextRunner.run(ctx -> assertThat(ctx.getBean(CacheManager.class).getCache("undeclared")).isNotNull());
    }

    @Test
    void fallback_preCreatesConfiguredCaches() {
        contextRunner
                .withPropertyValues("mcache.caches[0].name=products", "mcache.caches[1].name=categories")
                .run(ctx -> assertThat(ctx.getBean(CacheManager.class).getCacheNames())
                        .contains("products", "categories"));
    }

    @Test
    void fallback_servesCachedValueOnSecondCall() {
        contextRunner
                .withBean(CountingProductService.class)
                .run(ctx -> {
                    var service = ctx.getBean(CountingProductService.class);
                    var first = service.findProducts("books");
                    var second = service.findProducts("books");
                    assertThat(second).isEqualTo(first);
                    assertThat(service.invocations()).isEqualTo(1);
                });
    }
}
