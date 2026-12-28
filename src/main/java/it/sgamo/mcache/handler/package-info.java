/**
 * Cache error handling.
 *
 * <p>{@link it.sgamo.mcache.handler.LoggingCacheErrorHandler} logs cache failures and lets the cached
 * method run as if the cache were empty, so an unreachable cache never breaks the caller. It is public
 * API: applications that define their own {@code CachingConfigurer} can return it from
 * {@code errorHandler()}.
 */
package it.sgamo.mcache.handler;
