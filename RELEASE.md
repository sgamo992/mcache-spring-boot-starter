# Release notes

## 1.0.0-SNAPSHOT

- Auto-configured `RedisCacheManager` with per-cache TTL support
- `ConcurrentMapCacheManager` fallback when Redis is not on the classpath
- Tenant-aware cache key generation via pluggable `TenantKeyResolver` interface
- `NoOpTenantKeyResolver` default (single-tenant, no prefix)
- `LoggingCacheErrorHandler` — cache failures logged at WARN, never crash the app
- Single-colon key prefix (`cacheName:key`) for clean rendering in RedisInsight
- All beans guarded with `@ConditionalOnMissingBean` — fully overridable
- Zero-config defaults: works out of the box with no required properties
