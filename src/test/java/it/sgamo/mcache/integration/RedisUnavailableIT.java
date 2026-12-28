package it.sgamo.mcache.integration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.cache.CacheManager;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.ServerSocket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * Verifies that the application keeps working when Redis cannot be reached.
 *
 * <p>The Redis connection points to a free local port where nothing listens, so every cache operation
 * fails. The cached methods must still answer, read failures must be logged as warnings and no exception
 * may reach the caller. Spring Data Redis writes cache entries asynchronously, so a failed write is not
 * reported to the error handler at all. No Docker environment is needed.
 */
@SpringBootTest(
        classes = CacheTestApplication.class,
        properties = {
                "spring.data.redis.host=localhost",
                "spring.data.redis.timeout=500ms",
                "spring.data.redis.connect-timeout=500ms"
        })
@ExtendWith(OutputCaptureExtension.class)
class RedisUnavailableIT {

    private static final int CLOSED_PORT = freePort();

    @Autowired
    private CatalogService catalogService;

    @Autowired
    private CacheManager cacheManager;

    @DynamicPropertySource
    static void pointToAClosedPort(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.port", () -> CLOSED_PORT);
    }

    @Test
    void cacheManager_isStillTheRedisCacheManager() {
        assertThat(cacheManager).isInstanceOf(RedisCacheManager.class);
    }

    @Test
    void cachedMethod_answersWithoutThrowing() {
        assertThatCode(() -> catalogService.findProducts("books")).doesNotThrowAnyException();
    }

    @Test
    void everyCallRunsTheMethod_becauseNothingCanBeCached() {
        catalogService.resetInvocations();

        var first = catalogService.findProducts("books");
        var second = catalogService.findProducts("books");

        assertThat(first).isEqualTo("books#1");
        assertThat(second).isEqualTo("books#2");
    }

    @Test
    void readFailure_isLoggedAsAWarningWithTheRootCause(CapturedOutput output) {
        catalogService.findProducts("music");

        assertThat(output)
                .contains("WARN")
                .contains("Cache GET error on cache 'products' for key 'findProducts/music': "
                        + "RedisConnectionFailureException caused by ConnectException");
    }

    @Test
    void writeFailure_doesNotReachTheErrorHandler_becauseRedisWritesAreAsynchronous(CapturedOutput output) {
        catalogService.findProducts("films");

        assertThat(output).doesNotContain("Cache PUT error");
    }

    /**
     * Returns a local port with no server listening on it.
     */
    private static int freePort() {
        try (var socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
