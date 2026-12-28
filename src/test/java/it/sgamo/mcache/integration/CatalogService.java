package it.sgamo.mcache.integration;

import it.sgamo.mcache.support.ProductRecord;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Cached service used by the integration tests.
 *
 * <p>Every method uses the library's {@code cacheKeyGenerator} and counts how many times its body really
 * runs, so a test can tell a value computed by the method from one served by the cache. The return types
 * cover the values that are hardest to restore from JSON: records, {@code Long}, {@code LocalDate} and
 * immutable lists.
 */
@Service
public class CatalogService {

    private final AtomicInteger invocations = new AtomicInteger();

    /**
     * Returns a description of the products of a category, cached in {@code products}.
     *
     * @param category the product category
     * @return a description that includes the invocation number
     */
    @Cacheable(cacheNames = "products", keyGenerator = "cacheKeyGenerator")
    public String findProducts(String category) {
        return category + "#" + invocations.incrementAndGet();
    }

    /**
     * Returns the product categories, cached in {@code categories} (a cache without its own TTL).
     *
     * @return an immutable list of categories
     */
    @Cacheable(cacheNames = "categories", keyGenerator = "cacheKeyGenerator")
    public List<String> findCategories() {
        invocations.incrementAndGet();
        return List.of("books", "music");
    }

    /**
     * Returns a product as a record, cached in {@code values}.
     *
     * @param name the product name
     * @return the product
     */
    @Cacheable(cacheNames = "values", keyGenerator = "cacheKeyGenerator")
    public ProductRecord findProduct(String name) {
        invocations.incrementAndGet();
        return new ProductRecord(name, LocalDate.of(2026, 4, 9));
    }

    /**
     * Returns the number of products of a category as a {@code Long}, cached in {@code values}.
     *
     * @param category the product category
     * @return the product count
     */
    @Cacheable(cacheNames = "values", keyGenerator = "cacheKeyGenerator")
    public Long countProducts(String category) {
        invocations.incrementAndGet();
        return 42L;
    }

    /**
     * Returns the release date of a product, cached in {@code values}.
     *
     * @param name the product name
     * @return the release date
     */
    @Cacheable(cacheNames = "values", keyGenerator = "cacheKeyGenerator")
    public LocalDate releaseDate(String name) {
        invocations.incrementAndGet();
        return LocalDate.of(2026, 12, 28);
    }

    /**
     * Returns how many times the body of any method of this service has run.
     *
     * @return the number of real invocations
     */
    public int invocations() {
        return invocations.get();
    }

    /**
     * Resets the invocation counter.
     */
    public void resetInvocations() {
        invocations.set(0);
    }
}
