/**
 * Cache key generation.
 *
 * <p>{@link it.sgamo.mcache.keygen.TenantAwareKeyGenerator} is registered as the
 * {@code cacheKeyGenerator} bean and builds keys from the method name and its parameters.
 * {@link it.sgamo.mcache.keygen.TenantKeyResolver} is the extension point applications implement
 * to prefix keys with the current tenant when {@code mcache.tenant-aware=true};
 * {@link it.sgamo.mcache.keygen.NoOpTenantKeyResolver} is the default, which adds no prefix.
 *
 * <p>All types in this package are public API.
 */
package it.sgamo.mcache.keygen;
