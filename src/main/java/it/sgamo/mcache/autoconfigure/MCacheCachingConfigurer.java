package it.sgamo.mcache.autoconfigure;

import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.interceptor.CacheErrorHandler;

/**
 * {@link CachingConfigurer} that installs the active {@link CacheErrorHandler} into Spring's cache
 * infrastructure.
 *
 * <p>Spring accepts a single {@code CachingConfigurer}, so this bean is registered only when the
 * application does not define its own. Every other setting keeps Spring's defaults.
 */
@RequiredArgsConstructor
public class MCacheCachingConfigurer implements CachingConfigurer {

    private final CacheErrorHandler errorHandler;

    /**
     * Returns the error handler applied to every cache operation.
     *
     * @return the configured error handler
     */
    @Override
    public CacheErrorHandler errorHandler() {
        return errorHandler;
    }
}
