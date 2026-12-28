package it.sgamo.mcache.autoconfigure;

import it.sgamo.mcache.handler.LoggingCacheErrorHandler;
import it.sgamo.mcache.keygen.NoOpTenantKeyResolver;
import it.sgamo.mcache.keygen.TenantAwareKeyGenerator;
import it.sgamo.mcache.keygen.TenantKeyResolver;
import it.sgamo.mcache.redis.MCacheJsonRedisSerializer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.cache.interceptor.CacheInterceptor;
import org.springframework.cache.interceptor.SimpleCacheErrorHandler;
import org.springframework.cache.interceptor.KeyGenerator;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.RedisSerializer;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * Verifies the beans registered by {@link MCacheAutoConfiguration}: tenant key resolver, key generator,
 * error handler, caching configurer and the binding and validation of {@link MCacheProperties},
 * including how each of them backs off in favour of an application-provided bean.
 */
@ExtendWith(OutputCaptureExtension.class)
class MCacheAutoConfigurationTest {

    /**
     * Loads both auto-configurations; a mock RedisConnectionFactory satisfies
     * MCacheRedisAutoConfiguration without a real Redis server.
     */
    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    MCacheAutoConfiguration.class,
                    MCacheRedisAutoConfiguration.class,
                    MCacheInMemoryAutoConfiguration.class))
            .withBean(RedisConnectionFactory.class, () -> mock(RedisConnectionFactory.class));

    // -------------------------------------------------------------------------
    // mcache.enabled
    // -------------------------------------------------------------------------

    @Test
    void enabledFalse_registersNoLibraryBean() {
        contextRunner
                .withPropertyValues("mcache.enabled=false")
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();
                    assertThat(ctx).doesNotHaveBean(CacheManager.class);
                    assertThat(ctx).doesNotHaveBean(MCacheAutoConfiguration.KEY_GENERATOR_BEAN_NAME);
                    assertThat(ctx).doesNotHaveBean(TenantKeyResolver.class);
                    assertThat(ctx).doesNotHaveBean(CacheErrorHandler.class);
                    assertThat(ctx).doesNotHaveBean(CachingConfigurer.class);
                    assertThat(ctx).doesNotHaveBean(MCacheRedisAutoConfiguration.VALUE_SERIALIZER_BEAN_NAME);
                    assertThat(ctx).doesNotHaveBean(MCacheProperties.class);
                    assertThat(ctx).doesNotHaveBean(CacheInterceptor.class);
                });
    }

    @Test
    void enabledTrue_isTheDefault() {
        contextRunner.run(ctx -> assertThat(ctx.getBean(MCacheProperties.class).isEnabled()).isTrue());
    }

    // -------------------------------------------------------------------------
    // TenantKeyResolver
    // -------------------------------------------------------------------------

    @Test
    void noOpTenantKeyResolver_registeredByDefault() {
        contextRunner.run(ctx -> {
            assertThat(ctx).hasSingleBean(TenantKeyResolver.class);
            assertThat(ctx.getBean(TenantKeyResolver.class)).isInstanceOf(NoOpTenantKeyResolver.class);
        });
    }

    @Test
    void noOpTenantKeyResolver_returnsEmptyString() {
        contextRunner.run(ctx -> {
            var resolver = ctx.getBean(TenantKeyResolver.class);
            assertThat(resolver.resolveTenantKey()).isEmpty();
        });
    }

    @Test
    void customTenantKeyResolver_takesPreferenceOverNoOp() {
        contextRunner
                .withBean(TenantKeyResolver.class, () -> () -> "MY_TENANT")
                .run(ctx -> {
                    assertThat(ctx).hasSingleBean(TenantKeyResolver.class);
                    assertThat(ctx.getBean(TenantKeyResolver.class).resolveTenantKey()).isEqualTo("MY_TENANT");
                });
    }

    // -------------------------------------------------------------------------
    // KeyGenerator
    // -------------------------------------------------------------------------

    @Test
    void cacheKeyGenerator_beanIsRegistered() {
        contextRunner.run(ctx -> {
            assertThat(ctx).hasBean("cacheKeyGenerator");
            assertThat(ctx.getBean("cacheKeyGenerator")).isInstanceOf(TenantAwareKeyGenerator.class);
        });
    }

    @Test
    void cacheKeyGenerator_coexistsWithOtherKeyGeneratorBeans() {
        KeyGenerator other = (target, method, params) -> "other";
        contextRunner
                .withBean("otherKeyGenerator", KeyGenerator.class, () -> other)
                .run(ctx -> {
                    assertThat(ctx.getBean(MCacheAutoConfiguration.KEY_GENERATOR_BEAN_NAME)).isInstanceOf(TenantAwareKeyGenerator.class);
                    assertThat(ctx.getBean("otherKeyGenerator")).isSameAs(other);
                });
    }

    @Test
    void cacheKeyGenerator_isReplacedByABeanWithTheSameName() {
        KeyGenerator custom = (target, method, params) -> "custom";
        contextRunner
                .withBean(MCacheAutoConfiguration.KEY_GENERATOR_BEAN_NAME, KeyGenerator.class, () -> custom)
                .run(ctx -> {
                    assertThat(ctx).hasSingleBean(KeyGenerator.class);
                    assertThat(ctx.getBean(MCacheAutoConfiguration.KEY_GENERATOR_BEAN_NAME)).isSameAs(custom);
                });
    }

    @Test
    void cacheKeyGenerator_usesRegisteredTenantKeyResolver_whenTenantAware() {
        contextRunner
                .withPropertyValues("mcache.tenant-aware=true")
                .withBean(TenantKeyResolver.class, () -> () -> "TENANT_B")
                .run(ctx -> {
                    var kg = ctx.getBean("cacheKeyGenerator", KeyGenerator.class);
                    var method = Object.class.getMethod("hashCode");
                    assertThat(kg.generate(new Object(), method)).isEqualTo("TENANT_B_hashCode");
                });
    }

    @Test
    void cacheKeyGenerator_ignoresRegisteredTenantKeyResolver_whenNotTenantAware() {
        contextRunner
                .withBean(TenantKeyResolver.class, () -> () -> "TENANT_B")
                .run(ctx -> {
                    var kg = ctx.getBean("cacheKeyGenerator", KeyGenerator.class);
                    var method = Object.class.getMethod("hashCode");
                    assertThat(kg.generate(new Object(), method)).isEqualTo("hashCode");
                });
    }

    @Test
    void tenantAware_withoutCustomResolver_logsAWarning(CapturedOutput output) {
        contextRunner
                .withPropertyValues("mcache.tenant-aware=true")
                .run(ctx -> assertThat(output).contains("mcache.tenant-aware is enabled but no TenantKeyResolver bean is defined"));
    }

    // -------------------------------------------------------------------------
    // CacheErrorHandler
    // -------------------------------------------------------------------------

    @Test
    void errorHandler_isLoggingCacheErrorHandler() {
        contextRunner.run(ctx -> assertThat(ctx.getBean(CacheInterceptor.class).getErrorHandler())
                .isInstanceOf(LoggingCacheErrorHandler.class));
    }

    @Test
    void customCacheErrorHandler_takesPreferenceOverDefault() {
        CacheErrorHandler custom = new CacheErrorHandler() {
            @Override public void handleCacheGetError(RuntimeException e, Cache c, Object k) {}
            @Override public void handleCachePutError(RuntimeException e, Cache c, Object k, Object v) {}
            @Override public void handleCacheEvictError(RuntimeException e, Cache c, Object k) {}
            @Override public void handleCacheClearError(RuntimeException e, Cache c) {}
        };
        contextRunner
                .withBean(CacheErrorHandler.class, () -> custom)
                .run(ctx -> {
                    assertThat(ctx.getBean(CacheInterceptor.class).getErrorHandler()).isSameAs(custom);
                    assertThat(ctx.getBeansOfType(CacheErrorHandler.class)).hasSize(1);
                });
    }

    @Test
    void applicationCachingConfigurer_replacesTheLibraryOne() {
        var applicationHandler = new SimpleCacheErrorHandler();
        CachingConfigurer applicationConfigurer = new CachingConfigurer() {
            @Override
            public CacheErrorHandler errorHandler() {
                return applicationHandler;
            }
        };
        contextRunner
                .withBean(CachingConfigurer.class, () -> applicationConfigurer)
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();
                    assertThat(ctx).hasSingleBean(CachingConfigurer.class);
                    assertThat(ctx.getBean(CacheInterceptor.class).getErrorHandler()).isSameAs(applicationHandler);
                });
    }

    // -------------------------------------------------------------------------
    // CacheManager
    // -------------------------------------------------------------------------

    @Test
    void cacheManager_isRegistered() {
        contextRunner.run(ctx ->
                assertThat(ctx).hasSingleBean(CacheManager.class));
    }

    // -------------------------------------------------------------------------
    // Redis value serializer
    // -------------------------------------------------------------------------

    @Test
    void valueSerializer_isRegisteredByDefault() {
        contextRunner.run(ctx -> assertThat(ctx.getBean(MCacheRedisAutoConfiguration.VALUE_SERIALIZER_BEAN_NAME))
                .isInstanceOf(MCacheJsonRedisSerializer.class));
    }

    @Test
    void customValueSerializer_withTheSameName_replacesTheDefault() {
        RedisSerializer<Object> custom = RedisSerializer.java();
        contextRunner
                .withBean(MCacheRedisAutoConfiguration.VALUE_SERIALIZER_BEAN_NAME, RedisSerializer.class, () -> custom)
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();
                    assertThat(ctx.getBean(MCacheRedisAutoConfiguration.VALUE_SERIALIZER_BEAN_NAME)).isSameAs(custom);
                });
    }

    @Test
    void tenantAware_defaultsToFalse() {
        contextRunner.run(ctx -> {
            var props = ctx.getBean(MCacheProperties.class);
            assertThat(props.isTenantAware()).isFalse();
        });
    }

    @Test
    void tenantAware_canBeEnabledViaProperty() {
        contextRunner
                .withPropertyValues("mcache.tenant-aware=true")
                .run(ctx -> {
                    var props = ctx.getBean(MCacheProperties.class);
                    assertThat(props.isTenantAware()).isTrue();
                });
    }

    @Test
    void defaultTtl_defaultsToOneHour() {
        contextRunner.run(ctx -> assertThat(ctx.getBean(MCacheProperties.class).getDefaultTtl()).isEqualTo(Duration.ofHours(1)));
    }

    @Test
    void durations_acceptUnitsAndReadPlainNumbersAsMinutes() {
        contextRunner
                .withPropertyValues("mcache.default-ttl=2h", "mcache.caches.products.ttl=15")
                .run(ctx -> {
                    var props = ctx.getBean(MCacheProperties.class);
                    assertThat(props.getDefaultTtl()).isEqualTo(Duration.ofHours(2));
                    assertThat(props.ttlFor("products")).isEqualTo(Duration.ofMinutes(15));
                    assertThat(props.ttlFor("other")).isEqualTo(Duration.ofHours(2));
                });
    }

    @Test
    void negativeDefaultTtl_failsStartupNamingTheProperty() {
        contextRunner
                .withPropertyValues("mcache.default-ttl=-5m")
                .run(ctx -> assertThat(ctx).getFailure().rootCause()
                        .isInstanceOf(IllegalArgumentException.class)
                        .hasMessageContaining("mcache.default-ttl must not be negative"));
    }

    @Test
    void negativeCacheTtl_failsStartupNamingTheProperty() {
        contextRunner
                .withPropertyValues("mcache.caches.products.ttl=-1s")
                .run(ctx -> assertThat(ctx).getFailure().rootCause()
                        .hasMessageContaining("mcache.caches.products.ttl must not be negative"));
    }

    @Test
    void zeroTtl_isAccepted() {
        contextRunner
                .withPropertyValues("mcache.default-ttl=0")
                .run(ctx -> assertThat(ctx.getBean(MCacheProperties.class).getDefaultTtl()).isZero());
    }
}
