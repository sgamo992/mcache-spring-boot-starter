package it.sgamo.mcache.support;

import org.springframework.cache.annotation.Cacheable;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Test service with a cached method that counts how many times its body actually runs.
 *
 * <p>Used by context tests to prove that a cache manager really stores and returns values:
 * a second call with the same argument must not increase {@link #invocations()}.
 */
public class CountingProductService {

    private final AtomicInteger invocations = new AtomicInteger();

    /**
     * Returns a product description for the given category, cached in the {@code products} cache.
     *
     * @param category the product category
     * @return a description that includes the invocation number
     */
    @Cacheable(cacheNames = "products", keyGenerator = "cacheKeyGenerator")
    public String findProducts(String category) {
        return category + "#" + invocations.incrementAndGet();
    }

    /**
     * Returns how many times the body of {@link #findProducts(String)} has run.
     *
     * @return the number of real invocations
     */
    public int invocations() {
        return invocations.get();
    }
}
