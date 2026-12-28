package it.sgamo.mcache.autoconfigure;

import it.sgamo.mcache.handler.LoggingCacheErrorHandler;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.context.annotation.Bean;

/**
 * Auto-configuration that registers the default {@link CacheErrorHandler}.
 *
 * <p>This class is intentionally separated from {@link MCacheAutoConfiguration}
 * to avoid a circular dependency: {@link MCacheAutoConfiguration} implements
 * {@code CachingConfigurer} and needs a {@code CacheErrorHandler} injected, so the
 * bean must be available before that class is instantiated.
 *
 * <h2>Overriding the error handler</h2>
 * <p>Declare your own {@code CacheErrorHandler} bean in the consuming application
 * and the library default ({@link LoggingCacheErrorHandler}) will be skipped:
 *
 * <pre>{@code
 * @Bean
 * public CacheErrorHandler myCacheErrorHandler() {
 *     return new MyCacheErrorHandler(); // send alerts, rethrow, etc.
 * }
 * }</pre>
 *
 * @see LoggingCacheErrorHandler
 * @see MCacheAutoConfiguration
 */
@AutoConfiguration(before = MCacheAutoConfiguration.class)
@Slf4j
public class MCacheErrorHandlerAutoConfiguration {

    /**
     * Registers {@link LoggingCacheErrorHandler} as the default {@link CacheErrorHandler}.
     *
     * <p>Skipped automatically if the consuming application declares its own
     * {@code CacheErrorHandler} bean.
     *
     * @return the logging error handler
     */
    @Bean
    @ConditionalOnMissingBean(CacheErrorHandler.class)
    public CacheErrorHandler loggingCacheErrorHandler() {
        log.debug("No CacheErrorHandler found — registering LoggingCacheErrorHandler");
        return new LoggingCacheErrorHandler();
    }
}
