package it.sgamo.mcache.autoconfigure;

import lombok.Data;

/**
 * TTL specification for a single named cache.
 *
 * <pre>{@code
 * mcache.caches[0].name=authCache
 * mcache.caches[0].ttl-minutes=1
 * }</pre>
 */
@Data
public class MCacheSpec {

    /**
     * The cache name as used in {@code @Cacheable(value = "...")}.
     */
    private String name;

    /**
     * TTL for this specific cache in minutes.
     * When {@code null}, the parent {@link MCacheProperties#defaultTtlMinutes} is used.
     */
    private Long ttlMinutes;
}
