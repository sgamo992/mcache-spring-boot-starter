package it.sgamo.mcache.handler;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.LoggerFactory;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.cache.Cache;
import org.springframework.cache.concurrent.ConcurrentMapCache;

import java.net.ConnectException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * Verifies that {@link LoggingCacheErrorHandler} never rethrows and logs useful, compact messages.
 */
@ExtendWith(OutputCaptureExtension.class)
class LoggingCacheErrorHandlerTest {

    private final Logger logger = (Logger) LoggerFactory.getLogger(LoggingCacheErrorHandler.class);
    private final LoggingCacheErrorHandler handler = new LoggingCacheErrorHandler();
    private final Cache cache = new ConcurrentMapCache("products");
    private Level originalLevel;

    @BeforeEach
    void rememberLevel() {
        originalLevel = logger.getLevel();
        logger.setLevel(Level.INFO);
    }

    @AfterEach
    void restoreLevel() {
        logger.setLevel(originalLevel);
    }

    // -------------------------------------------------------------------------
    // Each handler method must swallow the exception (never rethrow)
    // -------------------------------------------------------------------------

    @Test
    void handlers_neverRethrow() {
        var error = new RuntimeException("Redis timeout");
        assertThatCode(() -> {
            handler.handleCacheGetError(error, cache, "k");
            handler.handleCachePutError(error, cache, "k", "v");
            handler.handleCacheEvictError(error, cache, "k");
            handler.handleCacheClearError(error, cache);
        }).doesNotThrowAnyException();
    }

    // -------------------------------------------------------------------------
    // Log content
    // -------------------------------------------------------------------------

    @Test
    void get_logsCacheKeyTypeAndMessage(CapturedOutput output) {
        handler.handleCacheGetError(new IllegalStateException("Redis timeout"), cache, "findProducts/books");

        assertThat(output).contains("WARN")
                .contains("Cache GET error on cache 'products' for key 'findProducts/books': IllegalStateException: Redis timeout");
    }

    @Test
    void put_logsTheRootCause(CapturedOutput output) {
        var wrapped = new RuntimeException("Could not connect", new ConnectException("Connection refused"));

        handler.handleCachePutError(wrapped, cache, "k", "v");

        assertThat(output).contains("Cache PUT error on cache 'products' for key 'k': RuntimeException caused by ConnectException: Connection refused");
    }

    @Test
    void evict_withoutMessage_logsTheTypeOnly(CapturedOutput output) {
        handler.handleCacheEvictError(new IllegalStateException(), cache, "k");

        assertThat(output).contains("Cache EVICT error on cache 'products' for key 'k': IllegalStateException");
    }

    @Test
    void clear_logsTheCacheName(CapturedOutput output) {
        handler.handleCacheClearError(new IllegalStateException("Cluster down"), cache);

        assertThat(output).contains("Cache CLEAR error on cache 'products': IllegalStateException: Cluster down");
    }

    @Test
    void stackTrace_isNotLoggedAtInfoLevel(CapturedOutput output) {
        handler.handleCacheGetError(new IllegalStateException("boom"), cache, "k");

        assertThat(output).doesNotContain("Stack trace of the cache GET error")
                .doesNotContain("at it.sgamo.mcache");
    }

    @Test
    void stackTrace_isLoggedAtDebugLevel(CapturedOutput output) {
        logger.setLevel(Level.DEBUG);

        handler.handleCacheGetError(new IllegalStateException("boom"), cache, "k");

        assertThat(output).contains("Stack trace of the cache GET error")
                .contains("java.lang.IllegalStateException: boom")
                .contains("at it.sgamo.mcache.handler.LoggingCacheErrorHandlerTest");
    }
}
