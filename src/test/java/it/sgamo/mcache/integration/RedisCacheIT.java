package it.sgamo.mcache.integration;

import it.sgamo.mcache.support.ProductRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.cache.CacheManager;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * End-to-end tests of the library against a real Redis server started by Testcontainers.
 *
 * <p>They check what unit tests with a mocked connection factory cannot: that values really reach Redis
 * under the expected key, with the configured TTL, and come back with their original type. The tests are
 * skipped when no Docker environment is available.
 *
 * <p>Spring Data Redis writes cache entries asynchronously, so a test waits for the key to appear in Redis
 * before reading it back or calling the cached method again.
 */
@SpringBootTest(
        classes = CacheTestApplication.class,
        properties = {
                "mcache.tenant-aware=true",
                "mcache.default-ttl=10m",
                "mcache.caches.products.ttl=5m",
                "mcache.redis.allowed-packages=it.sgamo.mcache"
        })
@Testcontainers(disabledWithoutDocker = true)
class RedisCacheIT {

    @Container
    @ServiceConnection(name = "redis")
    static final GenericContainer<?> REDIS = new GenericContainer<>(DockerImageName.parse("redis:7-alpine"))
            .withExposedPorts(6379);

    @Autowired
    private CatalogService catalogService;

    @Autowired
    private MutableTenantKeyResolver tenantKeyResolver;

    @Autowired
    private StringRedisTemplate redis;

    @Autowired
    private CacheManager cacheManager;

    @BeforeEach
    void startFromAnEmptyCache() {
        redis.execute(connection -> {
            connection.serverCommands().flushAll();
            return null;
        }, true);
        catalogService.resetInvocations();
    }

    @AfterEach
    void resetTenant() {
        tenantKeyResolver.setTenant("");
    }

    @Test
    void cacheManager_isTheLibraryRedisCacheManager() {
        assertThat(cacheManager).isInstanceOf(RedisCacheManager.class);
    }

    @Test
    void secondCall_isServedFromTheCache() {
        var first = catalogService.findProducts("books");
        awaitKey("products:findProducts/books");
        var second = catalogService.findProducts("books");

        assertThat(second).isEqualTo(first);
        assertThat(catalogService.invocations()).isEqualTo(1);
    }

    @Test
    void key_usesTheCacheNameWithASingleColonAndTheMethodWithItsParameters() {
        catalogService.findProducts("books");

        awaitKeys("products:findProducts/books");
    }

    @Test
    void key_withoutParameters_isTheMethodName() {
        catalogService.findCategories();

        awaitKeys("categories:findCategories");
    }

    @Test
    void key_withTenant_isPrefixedWithTheTenant() {
        tenantKeyResolver.setTenant("TENANT_A");

        catalogService.findProducts("books");

        awaitKeys("products:TENANT_A_findProducts/books");
    }

    @Test
    void differentTenants_doNotShareEntries() {
        tenantKeyResolver.setTenant("TENANT_A");
        var forTenantA = catalogService.findProducts("books");
        tenantKeyResolver.setTenant("TENANT_B");
        var forTenantB = catalogService.findProducts("books");

        assertThat(forTenantB).isNotEqualTo(forTenantA);
        assertThat(catalogService.invocations()).isEqualTo(2);
        awaitKeys("products:TENANT_A_findProducts/books", "products:TENANT_B_findProducts/books");
    }

    @Test
    void ttl_ofACacheWithItsOwnTtl_isThatTtl() {
        catalogService.findProducts("books");
        awaitKey("products:findProducts/books");

        assertThat(redis.getExpire("products:findProducts/books")).isBetween(290L, 300L);
    }

    @Test
    void ttl_ofACacheWithoutItsOwnTtl_isTheDefaultTtl() {
        catalogService.findCategories();
        awaitKey("categories:findCategories");

        assertThat(redis.getExpire("categories:findCategories")).isBetween(590L, 600L);
    }

    @Test
    void record_isRestoredWithItsType() {
        assertRestoredFromRedis(() -> catalogService.findProduct("Book"), "values:findProduct/Book", ProductRecord.class);
    }

    @Test
    void longValue_isRestoredWithItsType() {
        assertRestoredFromRedis(() -> catalogService.countProducts("books"), "values:countProducts/books", Long.class);
    }

    @Test
    void localDate_isRestoredWithItsType() {
        assertRestoredFromRedis(() -> catalogService.releaseDate("Book"), "values:releaseDate/Book", LocalDate.class);
    }

    @Test
    void immutableList_isRestoredAsAnEqualList() {
        assertRestoredFromRedis(catalogService::findCategories, "categories:findCategories", List.class);
    }

    @Test
    void value_isStoredAsJsonWithTypeInformation() {
        catalogService.findProduct("Book");
        awaitKey("values:findProduct/Book");

        assertThat(redis.opsForValue().get("values:findProduct/Book"))
                .contains("\"@class\":\"it.sgamo.mcache.support.ProductRecord\"")
                .contains("\"name\":\"Book\"");
    }

    /**
     * Calls a cached method twice and checks that the second result, read back from Redis, equals the
     * first one and has the expected type, while the method body ran only once.
     */
    private void assertRestoredFromRedis(Supplier<?> call, String key, Class<?> expectedType) {
        var computed = call.get();
        awaitKey(key);
        var cached = call.get();

        assertThat(cached).isInstanceOf(expectedType).isEqualTo(computed);
        assertThat(catalogService.invocations()).isEqualTo(1);
    }

    /**
     * Waits until the given key exists in Redis.
     */
    private void awaitKey(String key) {
        await().atMost(Duration.ofSeconds(5)).until(() -> Boolean.TRUE.equals(redis.hasKey(key)));
    }

    /**
     * Waits until Redis holds exactly the given keys.
     */
    private void awaitKeys(String... keys) {
        await().atMost(Duration.ofSeconds(5))
                .untilAsserted(() -> assertThat(redis.keys("*")).containsExactlyInAnyOrder(keys));
    }
}
