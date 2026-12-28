package it.sgamo.mcache.keygen;

import lombok.RequiredArgsConstructor;
import org.springframework.cache.interceptor.KeyGenerator;
import org.springframework.util.StringUtils;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.stream.Collectors;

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
 * <h2>Parameter rendering</h2>
 * <ul>
 *   <li>{@code null} is written as {@value #NULL_MARKER}</li>
 *   <li>arrays, primitive and nested ones included, are written by content
 *       ({@code [a, b]}), so equal arrays produce equal keys</li>
 *   <li>every other value uses {@code toString()}: parameter types must implement it
 *       consistently with {@code equals}</li>
 * </ul>
 *
 * <h2>Limitations</h2>
 * <p>Separators are not escaped: {@code ("a/b")} and {@code ("a", "b")} produce the same key, and
 * so do tenant {@code A} with method {@code B_x} and tenant {@code A_B} with method {@code x}.
 * The key contains the method name but not its class or parameter types, so overloads and
 * same-named methods of different classes sharing a cache can collide. Use an explicit
 * {@code key = "..."} SpEL expression or separate caches for those cases.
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
     * Text used in place of a {@code null} parameter.
     */
    public static final String NULL_MARKER = "<null>";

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
        var baseKey = params.length == 0
                ? method.getName()
                : method.getName() + "/" + Arrays.stream(params)
                        .map(TenantAwareKeyGenerator::render)
                        .collect(Collectors.joining("/"));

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

    /**
     * Renders one parameter as a key segment.
     */
    private static String render(Object param) {
        if (param == null) {
            return NULL_MARKER;
        }
        if (param.getClass().isArray()) {
            // deepToString handles primitive and nested arrays; strip the brackets of the wrapper array
            var wrapped = Arrays.deepToString(new Object[]{param});
            return wrapped.substring(1, wrapped.length() - 1);
        }
        return String.valueOf(param);
    }
}
