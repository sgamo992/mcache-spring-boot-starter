# mcache-spring-boot-starter

Spring Boot auto-configuration for a Redis cache layer with per-cache TTLs, readable and
tenant-aware cache keys, type-safe JSON values and caching that never breaks your application
when Redis is down.

[![License](https://img.shields.io/badge/license-Apache%202.0-blue.svg)](LICENSE)
![Java](https://img.shields.io/badge/Java-21%2B-orange.svg)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.x-brightgreen.svg)

---

## Why

Spring's cache abstraction is easy to start with, but every project ends up writing the same glue:

- **TTL per cache** without a `RedisCacheConfiguration` bean for each one;
- **values that come back with their own type**: with a plain JSON serializer a `Long` comes back
  as an `Integer`, a `LocalDate` as a `String`, and records fail to deserialize;
- **cache keys you can read** in a Redis GUI, optionally **isolated per tenant**;
- **resilience**: an unreachable Redis should mean a cache miss, not an HTTP 500.

This starter does all of that with one dependency and a few properties.

## Features

- `RedisCacheManager` auto-configured with a default TTL and per-cache TTLs (`mcache.caches.<name>.ttl`)
- JSON values written with their Java type on a dedicated Jackson 3 mapper, with an allow list of
  deserializable packages
- `cacheKeyGenerator` bean producing keys like `products:findProducts/books`, with an optional
  tenant prefix (`products:TENANT_A_findProducts/books`)
- Single-colon key prefix (`cacheName:key`), so RedisInsight shows no empty folders
- Cache errors logged as a single `WARN` line and swallowed: the method runs as if the cache missed
- In-memory fallback when Redis is not available on the classpath or not configured
- Optional transaction-aware cache writes
- Every bean is overridable, and the whole library can be switched off with `mcache.enabled=false`

## Requirements

| | Version |
|---|---|
| Java | 21 or later |
| Spring Boot | 4.x (built and tested with 4.2) |
| Redis (optional) | any version supported by Spring Data Redis 4; tested with Redis 7 |

Spring Boot 3.x is not supported: the library is built against Spring Boot 4 and Spring Framework 7.

## Installation

The library is distributed as source code. Build it and install it in your local Maven repository:

```bash
git clone https://github.com/sgamo992/mcache-spring-boot-starter.git
cd mcache-spring-boot-starter
./mvnw install
```

On Windows use `mvnw.cmd install`. Then add the dependency to your project:

```xml
<dependency>
    <groupId>it.sgamo</groupId>
    <artifactId>mcache-spring-boot-starter</artifactId>
    <version>1.0.0</version>
</dependency>
```

The version is the one in the `pom.xml` of the code you built: check out a release tag
(for example `git checkout v1.0.0`) to get a stable version.

For Redis caching add Spring Data Redis. Values are stored as JSON with **Jackson 3**: web
applications already have it, other applications need `jackson-databind` too. Versions come from
the Spring Boot BOM:

```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-data-redis</artifactId>
</dependency>
<dependency>
    <groupId>tools.jackson.core</groupId>
    <artifactId>jackson-databind</artifactId>
</dependency>
```

Without them the starter uses an [in-memory cache](#in-memory-fallback).

## Quick start

The starter registers itself through Spring Boot auto-configuration and enables caching: no
`@EnableCaching` or `@Import` is needed.

```properties
# application.properties
spring.data.redis.host=localhost
spring.data.redis.port=6379

mcache.default-ttl=1h
mcache.caches.products.ttl=10m
```

```java
@Service
public class ProductService {

    @Cacheable(value = "products", keyGenerator = "cacheKeyGenerator")
    public List<String> findProducts(String category) {
        // Runs only on a cache miss; the result is stored as products:findProducts/books
        return loadFromDatabase(category);
    }

    @CacheEvict(value = "products", keyGenerator = "cacheKeyGenerator")
    public void evictProducts(String category) {
        // Removes products:findProducts/books when called with "books"
    }
}
```

`findProducts("books")` runs once; the next calls within 10 minutes are answered by Redis.

---

## Configuration

All properties live under the `mcache` prefix and are listed in the configuration metadata, so
IDEs complete them.

| Property | Type | Default | Description |
|---|---|---|---|
| `mcache.enabled` | `boolean` | `true` | Turns the whole library on or off (caching, cache manager, key generator, error handler) |
| `mcache.tenant-aware` | `boolean` | `false` | Prefixes cache keys with the tenant returned by the `TenantKeyResolver` bean; when `false` the resolver is never called |
| `mcache.default-ttl` | `Duration` | `1h` | TTL of every cache without its own TTL; `0` means entries never expire |
| `mcache.caches.<name>.ttl` | `Duration` | `default-ttl` | TTL of the cache named `<name>`, as in `@Cacheable("<name>")` |
| `mcache.redis.allowed-packages` | `List<String>` | empty (any class) | Packages whose classes may be deserialized from Redis, besides `java.lang`, `java.util`, `java.time` and `java.math` |
| `mcache.redis.transaction-aware` | `boolean` | `false` | Applies cache writes made inside a transaction only when it commits |

Durations use the Spring Boot format (`30s`, `15m`, `2h`, `7d`); a plain number is read as minutes.
Negative values stop the application at startup with an error that names the property.

```properties
mcache.tenant-aware=true
mcache.default-ttl=7d
mcache.caches.products.ttl=30m
mcache.caches.auth.ttl=1m
mcache.redis.allowed-packages=com.example.catalog,com.example.shared
```

The same in YAML:

```yaml
mcache:
  tenant-aware: true
  default-ttl: 7d
  caches:
    products:
      ttl: 30m
    auth:
      ttl: 1m
  redis:
    allowed-packages:
      - com.example.catalog
      - com.example.shared
```

The Redis connection uses the standard Spring Boot properties (`spring.data.redis.host`, `port`,
`password`, `timeout`, `ssl.enabled`, ...).

---

## Cache keys

Name the `cacheKeyGenerator` bean in `@Cacheable`, `@CachePut` and `@CacheEvict`. Redis stores each
entry as `{cacheName}:{key}`, where the key is built from the method name and its parameters:

```
{methodName}                              →  findCategories
{methodName}/{param1}/{param2}/...        →  findProducts/books/10/50
{tenant}_{methodName}/{param1}/...        →  TENANT_A_findProducts/books/10/50
```

- Parameters are joined with `/` in declaration order; a method without parameters has no
  trailing slash.
- `null` is written as `<null>`.
- Arrays, primitive and nested ones included, are written by content: equal arrays give equal keys
  (`findByIds/[1, 2, 3]`).
- Any other value is written with its `toString()`.

The single colon after the cache name replaces Spring's default `::`, which makes RedisInsight show
an empty folder level.

### Multi-tenant keys

To isolate entries per tenant, set `mcache.tenant-aware=true` **and** register a
`TenantKeyResolver` bean:

```java
@Component
public class HeaderTenantKeyResolver implements TenantKeyResolver {

    @Override
    public String resolveTenantKey() {
        var attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        var tenant = attributes == null ? null : attributes.getRequest().getHeader("X-Tenant");
        return tenant == null ? "" : tenant;
    }
}
```

The returned value must never be `null` (return `""` for no prefix), should avoid `/`, `:` and
spaces, and must be stable during a request.

With `mcache.tenant-aware=false` the resolver is never called, so tenant isolation can be turned off
per profile without removing the bean. Without a resolver bean the starter registers
`NoOpTenantKeyResolver`, which returns `""`; enabling `tenant-aware` in that case logs a warning at
startup.

### Known limitations

The generator favours readable keys over strict uniqueness:

- **Separators are not escaped.** `find("a/b")` and `find("a", "b")` both produce `find/a/b`;
  tenant `A` with method `B_x` and tenant `A_B` with method `x` both produce `A_B_x`.
- **Only the method name is used.** Overloaded methods, or methods with the same name in different
  classes, collide when they share a cache.
- **Parameters need a meaningful `toString()`.** A type that does not override it renders as
  `ClassName@hash`, which changes on every call: the cache never hits and Redis keeps growing.
- `null` and the string `"<null>"` produce the same segment.

In these cases use an explicit SpEL key (`key = "#category + ':' + #page"`) or a dedicated cache.

---

## Serialization

Values are written to Redis as JSON together with their Java type, so a value read from the cache
has the class it had when it was stored: records, final classes, `Long`, `BigDecimal`, `LocalDate`,
`Instant`, enums, arrays and polymorphic collections all round-trip unchanged.

The serializer has its own Jackson mapper, so the application's web JSON settings do not change the
data in Redis. `JacksonModule` beans in the context are registered on it.

### Security

Because the class to instantiate is read from the stored JSON, restrict it in production, especially
when other systems can write to the same Redis instance:

```properties
mcache.redis.allowed-packages=com.example.catalog,com.example.shared
```

Classes in `java.lang`, `java.util`, `java.time` and `java.math`, and arrays, are always allowed.
When the property is empty **every class is accepted** and a warning is logged at startup.

### Limitations

- Immutable JDK collections (`List.of`, `Set.of`, `Map.of`) come back as equal collections of the
  same interface, but not of the same implementation class.
- `Optional` return values are unwrapped by Spring's cache abstraction before they are stored and
  wrapped again on read.

---

## Error handling

The starter installs `LoggingCacheErrorHandler`, so a cache failure never reaches the caller:

| Failure | Effect |
|---|---|
| `GET` | Treated as a cache miss: the method runs normally |
| `PUT` | The result is returned to the caller, just not cached |
| `EVICT` | Stale entries may remain until their TTL expires |
| `CLEAR` | Logged; the application continues |

Each failure is logged as one `WARN` line with the cache name, the key, the exception type and,
when the exception wraps another one, the type and message of its root cause:

```
WARN  LoggingCacheErrorHandler - Cache GET error on cache 'products' for key 'findProducts/books': RedisConnectionFailureException caused by ConnectException: Connection refused
```

Set the handler's logger to `DEBUG` to also get the stack trace:

```properties
logging.level.it.sgamo.mcache.handler.LoggingCacheErrorHandler=DEBUG
```

Spring Data Redis 4 writes cache entries asynchronously: a `PUT` that fails because Redis is
unreachable does not throw and never reaches the error handler, so only the `GET` failure is logged.

Keep `spring.data.redis.timeout` short (for example `500ms`): while Redis is down, every cached call
waits for the timeout before running the method.

---

## In-memory fallback

When the Redis cache manager cannot be created, the starter registers Spring's
`ConcurrentMapCacheManager`. This happens when:

- `spring-data-redis` is not on the classpath;
- there is no `RedisConnectionFactory` bean, for example because Spring Boot's Redis
  auto-configuration is excluded;
- Jackson 3 is not on the classpath.

Caches are created on first use, and the ones listed under `mcache.caches` at startup. If Spring
Boot's own cache auto-configuration (`spring-boot-starter-cache`) is present, its cache manager, for
example one chosen with `spring.cache.type`, is used instead.

> **The in-memory cache ignores every TTL and has no size limit.** It is meant for tests, local
> development and services that do not need a shared cache.

---

## Transactions

By default cache writes happen immediately. With `mcache.redis.transaction-aware=true`, a
`@CachePut` or `@CacheEvict` executed inside a Spring-managed transaction is applied only when the
transaction commits and discarded on rollback, so the cache never holds data that the database
rolled back. Outside a transaction the setting has no effect.

With this setting `RedisCacheManager#getCacheConfigurations()` fails, because the caches are wrapped
in a `TransactionAwareCacheDecorator`: read a single cache through `getCache(name)` and the
decorator's `getTargetCache()` instead.

---

## Customization

Every bean of the starter backs off when the application declares its own:

```java
@Configuration
public class CacheCustomization {

    // Replaces the key generator: the bean name must be "cacheKeyGenerator".
    // KeyGenerator beans with other names coexist with the library's one.
    @Bean(MCacheAutoConfiguration.KEY_GENERATOR_BEAN_NAME)
    public KeyGenerator cacheKeyGenerator() {
        return (target, method, params) -> method.getName();
    }

    // Replaces the error handler, for example to send alerts
    @Bean
    public CacheErrorHandler cacheErrorHandler() {
        return new SimpleCacheErrorHandler();
    }

    // Replaces the Redis value serializer: the bean name matters
    @Bean(MCacheRedisAutoConfiguration.VALUE_SERIALIZER_BEAN_NAME)
    public RedisSerializer<Object> mcacheRedisValueSerializer() {
        return RedisSerializer.json();
    }

    // Tunes the library's RedisCacheManager without replacing it
    // (needs spring-boot-starter-cache on the classpath)
    @Bean
    public RedisCacheManagerBuilderCustomizer statisticsCustomizer() {
        return builder -> builder.enableStatistics();
    }
}
```

A `CacheManager` bean of the application replaces the library's cache manager entirely, TTLs and
serializer included.

### Your own CachingConfigurer

Spring accepts a single `CachingConfigurer`. When the application defines one, the library's
configurer backs off and the error handler is no longer installed automatically: return it from
your configurer.

```java
@Configuration
public class CachingConfig implements CachingConfigurer {

    @Override
    public CacheErrorHandler errorHandler() {
        return new LoggingCacheErrorHandler();
    }
}
```

### Switching the library off

`mcache.enabled=false` removes everything the starter registers, `@EnableCaching` included, for
example in a profile where the application configures caching itself.

---

## Building from source

```bash
# Unit tests, integration tests and coverage check
./mvnw verify

# Install in the local Maven repository without running the tests
./mvnw install -DskipTests
```

`./mvnw verify` runs:

- **unit tests** (`*Test.java`) with a mocked `RedisConnectionFactory`, no Redis needed;
- **integration tests** (`*IT.java`) against a real Redis started by
  [Testcontainers](https://testcontainers.com/). They need Docker: without it the tests that use
  Redis are skipped and the build stays green;
- **coverage** with JaCoCo on unit and integration tests together. The report is written to
  `target/site/jacoco/index.html` and the build fails below 80% line or 70% branch coverage.

## Contributing

Contributions are welcome: read [CONTRIBUTING.md](CONTRIBUTING.md) before opening a pull request.
Changes are listed in [CHANGELOG.md](CHANGELOG.md).

## Security

Do not open public issues for vulnerabilities: follow [SECURITY.md](SECURITY.md).

## License

Released under the [Apache License 2.0](LICENSE).
