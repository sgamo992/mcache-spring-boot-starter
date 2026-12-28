package it.sgamo.mcache.autoconfigure;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * Redis-specific settings, bound from {@code mcache.redis.*}.
 *
 * <pre>{@code
 * mcache.redis.allowed-packages=com.example.catalog.dto,com.example.shared
 * mcache.redis.transaction-aware=true
 * }</pre>
 */
@Data
public class MCacheRedisProperties {

    /**
     * Package prefixes whose classes may be deserialized from the cache, in addition to
     * {@code java.lang}, {@code java.util}, {@code java.time} and {@code java.math}.
     *
     * <p>When empty, every class is accepted and a warning is logged at startup: set it to
     * the packages of the cached DTOs to restrict polymorphic deserialization.
     */
    private List<String> allowedPackages = new ArrayList<>();

    /**
     * Whether cache puts and evictions made inside a Spring-managed transaction are deferred until
     * the transaction commits (and dropped on rollback). Outside a transaction it has no effect.
     *
     * <p>Default: {@code false}, as in Spring's {@code RedisCacheManager}.
     */
    private boolean transactionAware = false;
}
