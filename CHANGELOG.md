# Changelog

All notable changes to this project are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [1.0.0] - 2026-12-28

First public release.

### Added

- Auto-configured `RedisCacheManager` for Spring Boot 4 with a default TTL (`mcache.default-ttl`)
  and per-cache TTLs (`mcache.caches.<name>.ttl`), written as `Duration` values.
- JSON value serializer on a dedicated Jackson 3 mapper that stores the Java type of each value,
  so records, final classes, `Long`, `BigDecimal` and `java.time` types come back unchanged.
- `mcache.redis.allowed-packages` to restrict the classes that may be deserialized from Redis.
- `cacheKeyGenerator` bean producing readable keys (`findProducts/books`), with stable keys for
  arrays and `null` parameters.
- Tenant-prefixed keys through a `TenantKeyResolver` bean, enabled with `mcache.tenant-aware`.
- Single-colon key prefix (`cacheName:key`) for a clean tree in Redis GUI tools.
- `LoggingCacheErrorHandler`: cache errors are logged as one `WARN` line with their root cause,
  with the stack trace at `DEBUG`, and never reach the caller.
- In-memory fallback (`ConcurrentMapCacheManager`) that creates caches on first use when Redis is
  not available.
- `mcache.redis.transaction-aware` to apply cache writes only when the surrounding transaction
  commits.
- `mcache.enabled` to switch the whole library off.
- Support for `RedisCacheManagerBuilderCustomizer` beans and for an application-defined
  `CachingConfigurer`.
- Every bean can be replaced by declaring one of the same type or name.

[Unreleased]: https://github.com/sgamo992/mcache-spring-boot-starter/compare/v1.0.0...HEAD
[1.0.0]: https://github.com/sgamo992/mcache-spring-boot-starter/releases/tag/v1.0.0
