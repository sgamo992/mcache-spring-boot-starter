package it.sgamo.mcache.keygen;

import lombok.RequiredArgsConstructor;
import org.springframework.cache.interceptor.KeyGenerator;
import org.springframework.util.StringUtils;

import java.lang.reflect.Method;

/**
 * A Spring {@link KeyGenerator} that produces multi-tenant cache keys by combining
 * the current tenant identifier with the method name and its parameters.
 *
 * <h2>Key format</h2>
 * <p>When tenant awareness is enabled ({@code mcache.tenant-aware=true}) and the
 * {@link TenantKeyResolver} returns a non-blank tenant key:
 * <pre>{@code
 * {tenantKey}_{methodName}/{param1}/{param2}/...
 *
 * Example:  TENANT_A_findProducts/books
 * }</pre>
 *
 * <p>When tenant awareness is disabled (the resolver is then never called) or the tenant key
 * is blank (e.g. {@link NoOpTenantKeyResolver}):
 * <pre>{@code
 * {methodName}/{param1}/{param2}/...
 *
 * Example:  findProducts/books
 * }</pre>
 *
 * <h2>Usage</h2>
 * <p>Reference the bean name {@code "cacheKeyGenerator"} in {@code @Cacheable}:
 * <pre>{@code
 * @Cacheable(value = "defaultCache", keyGenerator = "cacheKeyGenerator")
 * public List<ProductDto> findProducts(String category) { ... }
 * }</pre>
 *
 * <p>The bean is automatically registered by
 * {@link it.sgamo.mcache.autoconfigure.MCacheAutoConfiguration}.
 *
 * @see TenantKeyResolver
 * @see NoOpTenantKeyResolver
 */
@RequiredArgsConstructor
public class TenantAwareKeyGenerator implements KeyGenerator {

    /**
     * The {@link TenantKeyResolver} used to obtain the current tenant prefix.
     * Injected via constructor to keep this class testable without a Spring context.
     */
    private final TenantKeyResolver tenantKeyResolver;

    /**
     * Whether the tenant prefix is applied. When {@code false} the resolver is never invoked.
     */
    private final boolean tenantAware;

    /**
     * Generates a cache key for the given target object, method, and parameters.
     *
     * <p>The algorithm:
     * <ol>
     *   <li>Build the base key: {@code {methodName}} or {@code {methodName}/{param1}/{param2}/...} when parameters are present</li>
     *   <li>If tenant awareness is enabled, resolve the tenant key via {@link TenantKeyResolver#resolveTenantKey()}
     *       and, when it is not blank, prepend it: {@code {tenantKey}_{baseKey}}</li>
     * </ol>
     *
     * @param target the bean on which the cached method is called (not used in key)
     * @param method the cached method
     * @param params the method parameters, joined with {@code /}
     * @return the generated cache key as a {@link String}
     */
    @Override
    public Object generate(Object target, Method method, Object... params) {
        // Build the method+params portion of the key: "methodName" or "methodName/param1/param2/..."
        String paramsStr = StringUtils.arrayToDelimitedString(params, "/");
        String baseKey = StringUtils.hasText(paramsStr)
                ? method.getName() + "/" + paramsStr
                : method.getName();

        if (!tenantAware) {
            return baseKey;
        }

        // Resolve the tenant prefix
        String tenantKey = tenantKeyResolver.resolveTenantKey();

        // Prepend tenant key only when it is non-blank
        if (StringUtils.hasText(tenantKey)) {
            return tenantKey + "_" + baseKey;
        }

        return baseKey;
    }
}
