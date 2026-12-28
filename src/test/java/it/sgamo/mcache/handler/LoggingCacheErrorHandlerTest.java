package it.sgamo.mcache.handler;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cache.Cache;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LoggingCacheErrorHandlerTest {

    @Mock
    private Cache cache;

    private LoggingCacheErrorHandler handler;

    @BeforeEach
    void setUp() {
        handler = new LoggingCacheErrorHandler();
        when(cache.getName()).thenReturn("testCache");
    }

    // -------------------------------------------------------------------------
    // Each handler method must swallow the exception (never rethrow)
    // -------------------------------------------------------------------------

    @Test
    void handleCacheGetError_doesNotThrow() {
        assertThatCode(() ->
                handler.handleCacheGetError(new RuntimeException("Redis timeout"), cache, "myKey"))
                .doesNotThrowAnyException();
    }

    @Test
    void handleCachePutError_doesNotThrow() {
        assertThatCode(() ->
                handler.handleCachePutError(new RuntimeException("Serialization failed"), cache, "myKey", "myValue"))
                .doesNotThrowAnyException();
    }

    @Test
    void handleCacheEvictError_doesNotThrow() {
        assertThatCode(() ->
                handler.handleCacheEvictError(new RuntimeException("Connection refused"), cache, "myKey"))
                .doesNotThrowAnyException();
    }

    @Test
    void handleCacheClearError_doesNotThrow() {
        assertThatCode(() ->
                handler.handleCacheClearError(new RuntimeException("Cluster down"), cache))
                .doesNotThrowAnyException();
    }

    // -------------------------------------------------------------------------
    // Verify the cache name is accessed (ensures the log line has context)
    // -------------------------------------------------------------------------

    @Test
    void handleCacheGetError_accessesCacheName() {
        handler.handleCacheGetError(new RuntimeException("err"), cache, "k");
        org.mockito.Mockito.verify(cache).getName();
    }

    @Test
    void handleCachePutError_accessesCacheName() {
        handler.handleCachePutError(new RuntimeException("err"), cache, "k", "v");
        org.mockito.Mockito.verify(cache).getName();
    }

    @Test
    void handleCacheEvictError_accessesCacheName() {
        handler.handleCacheEvictError(new RuntimeException("err"), cache, "k");
        org.mockito.Mockito.verify(cache).getName();
    }

    @Test
    void handleCacheClearError_accessesCacheName() {
        handler.handleCacheClearError(new RuntimeException("err"), cache);
        org.mockito.Mockito.verify(cache).getName();
    }
}
