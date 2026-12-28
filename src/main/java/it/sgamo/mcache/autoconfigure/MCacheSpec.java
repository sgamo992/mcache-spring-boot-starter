package it.sgamo.mcache.autoconfigure;

import lombok.Data;
import org.springframework.boot.convert.DurationUnit;

import java.time.Duration;
import java.time.temporal.ChronoUnit;

/**
 * Settings of a single named cache, bound from {@code mcache.caches.<name>.*}.
 *
 * <pre>{@code
 * mcache.caches.auth.ttl=1m
 * }</pre>
 */
@Data
public class MCacheSpec {

    /**
     * TTL of this cache. A plain number is read as minutes; {@code 0} means "never expire" on
     * Redis. When not set, {@code mcache.default-ttl} is used.
     */
    @DurationUnit(ChronoUnit.MINUTES)
    private Duration ttl;
}
