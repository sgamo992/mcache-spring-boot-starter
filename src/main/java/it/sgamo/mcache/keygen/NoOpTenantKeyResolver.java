package it.sgamo.mcache.keygen;

/**
 * Default (no-op) implementation of {@link TenantKeyResolver} used when the
 * consuming application does not register its own resolver bean.
 *
 * <p>This implementation always returns an empty string, which causes
 * {@link TenantAwareKeyGenerator} to omit the tenant prefix entirely.
 * Cache keys will have the format:
 * <pre>{@code
 * {methodName}/{param1}/{param2}/...
 * }</pre>
 *
 * <p>This bean is registered automatically by {@link it.sgamo.mcache.autoconfigure.MCacheAutoConfiguration}
 * via {@code @ConditionalOnMissingBean(TenantKeyResolver.class)}, so it is only
 * active when the application does not provide its own implementation.
 *
 * <h2>Replacing this bean</h2>
 * <p>Define your own {@code TenantKeyResolver} bean and the starter will use
 * that instead; set {@code mcache.tenant-aware=true} to apply its prefix:
 * <pre>{@code
 * @Component
 * public class MyResolver implements TenantKeyResolver {
 *     public String resolveTenantKey() { return tenantContext.currentTenantId(); }
 * }
 * }</pre>
 *
 * @see TenantKeyResolver
 * @see TenantAwareKeyGenerator
 */
public class NoOpTenantKeyResolver implements TenantKeyResolver {

    /**
     * Returns an empty string, effectively disabling the tenant prefix in cache keys.
     *
     * @return always {@code ""}
     */
    @Override
    public String resolveTenantKey() {
        return "";
    }
}
