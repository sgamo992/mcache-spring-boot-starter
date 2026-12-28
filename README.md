# mcache-spring-boot-starter

A reusable **Spring Boot auto-configuration starter** for cache management.  
Drop it into any Spring Boot project to get a production-ready Redis cache layer with zero boilerplate.

---

## Compatibility

| Consumer project | Works? | Notes |
|---|---|---|
| Spring Boot 4.2.x + Java 21 | Yes | Built and tested against this line |
| Spring Boot 4.0–4.1 + Java 21 | Not tested | Same auto-configuration SPI; may work but is not verified |
| Spring Boot 4.x + Java < 21 | No | Bytecode compiled with `--release 21`; JVM will refuse to load the classes |
| Spring Boot 3.x or older | No | Built against Spring Boot 4 / Spring Framework 7 APIs |

**Hard requirements:**
- Java 21 or higher
- Spring Boot 4.x

## Installation

Add the dependency to your project's `pom.xml`:

```xml
<dependency>
    <groupId>it.sgamo</groupId>
    <artifactId>mcache-spring-boot-starter</artifactId>
    <version>1.0.0-SNAPSHOT</version>
</dependency>
```

If you want Redis caching (recommended for production), also add:

```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-data-redis</artifactId>
</dependency>
```

Cache values are stored in Redis as JSON with **Jackson 3**. Web applications already have it;
otherwise add it too (the version comes from the Spring Boot BOM):

```xml
<dependency>
    <groupId>tools.jackson.core</groupId>
    <artifactId>jackson-databind</artifactId>
</dependency>
```

That's it. The starter registers itself automatically via Spring Boot's auto-configuration mechanism — no `@Import` or `@EnableXxx` needed.

---

## Configuration

All properties live under the `mcache` prefix.

### Minimal

```properties
# application.properties

# Default TTL for all caches. Default: 1h
mcache.default-ttl=1h
```

### Full example

```properties
# application.properties

# Enable tenant-prefixed keys (see TenantKeyResolver section below). Default: false
mcache.tenant-aware=true

# Default TTL for caches not listed below
mcache.default-ttl=7d

# Per-cache TTL: the key after "caches." is the cache name used in @Cacheable.
# The cache inherits serializer and key prefix, and overrides the TTL only.
mcache.caches.products.ttl=30m

# Auth cache expires much faster
mcache.caches.auth.ttl=1m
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
```

**Durations** use Spring Boot's format (`30s`, `15m`, `2h`, `7d`); a plain number is read as
minutes. On Redis a TTL of `0` means *entries never expire*. Negative values stop the application
at startup with an error that names the property.

### Redis connection

Configure the Redis connection using standard Spring Boot properties:

```properties
spring.data.redis.host=localhost
spring.data.redis.port=6379
spring.data.redis.database=0
spring.data.redis.timeout=1000
spring.data.redis.password=your-secret   # optional
```

### All available properties

| Property | Type | Default | Description |
|---|---|---|---|
| `mcache.enabled` | `boolean` | `true` | Turns the whole library on or off (caching, cache manager, key generator, error handler) |
| `mcache.tenant-aware` | `boolean` | `false` | Prepend the tenant key from the `TenantKeyResolver` bean to cache keys; when `false` the resolver is never called |
| `mcache.default-ttl` | `Duration` | `1h` | Default TTL; plain numbers are minutes, `0` = never expire |
| `mcache.caches.<name>.ttl` | `Duration` | — (uses `default-ttl`) | TTL of the cache named `<name>` (as in `@Cacheable("<name>")`) |
| `mcache.redis.transaction-aware` | `boolean` | `false` | Defer cache puts/evictions made inside a transaction until it commits (see below) |
| `mcache.redis.allowed-packages` | `List<String>` | empty (any class) | Packages whose classes may be deserialized from Redis, besides `java.lang`, `java.util`, `java.time`, `java.math` |

---

## Using the cache key generator

Reference `"cacheKeyGenerator"` in any `@Cacheable`, `@CacheEvict`, or `@CachePut` annotation.

### No parameters

When the method has no parameters, the key is just the method name — **no trailing slash is appended**.

```java
@Cacheable(value = "defaultCache", keyGenerator = "cacheKeyGenerator")
public List<CategoryDto> getCategories() {
    // Cached under: getCategories
    return categoryRepository.findAll();
}
```

> **Note on Redis GUI tools (e.g. RedisInsight):** the library uses a single colon `{cacheName}:` as the
> key prefix instead of Spring's default `{cacheName}::`. The double colon would cause RedisInsight to
> render a phantom empty folder because it splits on `:` and the double colon produces an empty segment.
> Keys are stored as `defaultCache:getCategories`, which RedisInsight renders correctly as
> `defaultCache` → `getCategories` with no extra nesting.

### Single parameter

```java
@Cacheable(value = "defaultCache", keyGenerator = "cacheKeyGenerator")
public ProductDto findProductById(Long productId) {
    // Cached under: findProductById/42
    return productRepository.findById(productId);
}
```

### Multiple parameters

All parameters are joined with `/` in the order they appear in the method signature:

```java
@Cacheable(value = "defaultCache", keyGenerator = "cacheKeyGenerator")
public List<ProductDto> findProducts(String category, BigDecimal minPrice, BigDecimal maxPrice) {
    // Cached under: findProducts/books/10/50
    return productRepository.findByCategoryAndPriceBetween(category, minPrice, maxPrice);
}
```

> **Important:** every unique combination of parameter values produces a distinct cache entry.
> `findProducts("books", min, max)` and `findProducts("music", min, max)` are stored separately.

### Evicting a specific entry

Pass the same parameters you used when caching to target the exact key:

```java
@CacheEvict(value = "defaultCache", keyGenerator = "cacheKeyGenerator")
public void evictProducts(String category, BigDecimal minPrice, BigDecimal maxPrice) {
    // Removes findProducts/books/10/50
}
```

### Generated key format

```
# Default (tenant-aware=false) — no prefix:
{methodName}
→  getCategories

{methodName}/{param1}/{param2}/...
→  findProducts/books/10/50

# With tenant prefix (tenant-aware=true + custom TenantKeyResolver):
{tenantKey}_{methodName}
→  TENANT_A_getCategories

{tenantKey}_{methodName}/{param1}/{param2}/...
→  TENANT_A_findProducts/books/10/50
```

How parameters are written:

- `null` becomes `<null>`: `findProducts/<null>/10`
- arrays (primitive and nested ones included) are written by content, so equal arrays give equal
  keys: `findByIds/[1, 2, 3]`
- any other value uses its `toString()`

### Key format limitations

The generator favours readable keys over strict uniqueness. Be aware of these cases:

- **Separators are not escaped.** `find("a/b")` and `find("a", "b")` both produce `find/a/b`;
  tenant `A` with method `B_x` and tenant `A_B` with method `x` both produce `A_B_x`. This matters
  only when values contain `/` or `_` and the methods share a cache.
- **Only the method name is used.** Overloaded methods, or methods with the same name in different
  classes, collide when they share a cache.
- **Parameters need a meaningful `toString()`.** A type that does not override it renders as
  `ClassName@hash`, which differs on every call: the cache never hits and Redis keeps growing.
- `<null>` and the string `"<null>"` produce the same segment.

For these cases use an explicit SpEL key (`@Cacheable(value = "products", key = "#category + ':' + #page")`)
or a dedicated cache.

---

## Multi-tenant cache keys (TenantKeyResolver)

To enable per-tenant cache isolation, turn tenant awareness on **and** register a
`TenantKeyResolver` bean. Both are required:

```properties
mcache.tenant-aware=true
```

```java
import it.sgamo.mcache.keygen.TenantKeyResolver;

@Component
public class MyTenantKeyResolver implements TenantKeyResolver {

    @Autowired
    private TenantContext tenantContext;

    @Override
    public String resolveTenantKey() {
        // Return a stable, URL-safe string that identifies the current tenant.
        // Examples: tenant ID, organisation ID, account ID…
        return tenantContext.currentTenantId();
    }
}
```

**Rules for the returned value:**
- Must be non-null (return `""` to disable prefixing for that request)
- Must be URL-safe (avoid `/`, `:`, spaces)
- Must be stable for the duration of a single request

With `mcache.tenant-aware=false` (the default) the resolver is never called and keys have no
prefix, even if a resolver bean exists: this lets you switch tenant isolation off per profile
without removing the bean.

When no `TenantKeyResolver` bean is found in the context, the starter registers
`NoOpTenantKeyResolver` which returns `""` — keys are generated without any prefix. Enabling
`mcache.tenant-aware` in that case logs a warning at startup.

---

## Error handling

The starter installs `LoggingCacheErrorHandler` globally. This means:

- Cache `GET` failure → **treated as a cache miss** (method executes normally)
- Cache `PUT` failure → **method result still returned** to the caller, just not cached
- Cache `EVICT` failure → **stale entries may remain** until TTL expires
- Cache `CLEAR` failure → **logged, application continues**

Each failure is logged as one `WARN` line with the cache name, the key, the exception type and,
when the exception wraps another one, the type and message of the root cause:

```
WARN  LoggingCacheErrorHandler - Cache GET error on cache 'products' for key 'findProductById/42': RedisConnectionFailureException caused by ConnectException: Connection refused
```

To see the full stack trace, set the handler's logger to `DEBUG`:

```properties
logging.level.it.sgamo.mcache.handler.LoggingCacheErrorHandler=DEBUG
```

This prevents Redis downtime from crashing the application.

> **Note on Redis writes:** Spring Data Redis 4 writes cache entries asynchronously, so a `PUT` that
> fails because Redis is unreachable does not throw and never reaches the error handler: only the `GET`
> failure is logged. The caller still receives the method result, which is simply not cached.

### Overriding the error handler

If logging is not enough (e.g. you need alerts or want to rethrow), declare your own `CacheErrorHandler` bean — the library default is skipped automatically:

```java
@Bean
public CacheErrorHandler myCacheErrorHandler() {
    return new CacheErrorHandler() {
        @Override
        public void handleCacheGetError(RuntimeException ex, Cache cache, Object key) {
            alertingService.sendAlert("Cache GET failure on " + cache.getName(), ex);
        }
        @Override
        public void handleCachePutError(RuntimeException ex, Cache cache, Object key, Object value) {
            alertingService.sendAlert("Cache PUT failure on " + cache.getName(), ex);
        }
        @Override
        public void handleCacheEvictError(RuntimeException ex, Cache cache, Object key) {
            alertingService.sendAlert("Cache EVICT failure on " + cache.getName(), ex);
        }
        @Override
        public void handleCacheClearError(RuntimeException ex, Cache cache) {
            alertingService.sendAlert("Cache CLEAR failure on " + cache.getName(), ex);
        }
    };
}
```

### Using your own CachingConfigurer

Spring accepts a single `CachingConfigurer`. If your application defines one, the library's
configurer is skipped and the error handler is no longer installed automatically: return it from
your own configurer, reusing the library's handler if you like:

```java
@Configuration
public class CachingConfig implements CachingConfigurer {

    @Override
    public CacheErrorHandler errorHandler() {
        return new LoggingCacheErrorHandler();
    }
}
```

---

## Fallback: in-memory cache (no Redis)

When the Redis cache manager cannot be created, the starter uses `ConcurrentMapCacheManager`
(Spring's built-in in-memory cache). This happens when:

- `spring-data-redis` is not on the classpath;
- it is on the classpath but there is no `RedisConnectionFactory` bean (for example the Spring Boot
  Redis auto-configuration is excluded);
- Jackson 3 is not on the classpath.

If Spring Boot's own cache auto-configuration (`spring-boot-starter-cache`) is present, it runs
before the fallback and its cache manager (for example one selected with `spring.cache.type`) is
used instead. The fallback is ideal for:

- Unit and integration tests
- Local development without Docker/Redis
- Microservices that don't need distributed caching

Any cache name used in an annotation is created on first use; the caches listed in
`mcache.caches` are created at startup.

> **Note:** The in-memory cache **ignores all TTL settings** (`mcache.default-ttl`
> and the per-cache TTLs) and has no size limit. It is not suitable
> for production use with high-memory workloads. Add `spring-boot-starter-data-redis`
> and configure `spring.data.redis.*` for production.

---

## Transactions (Redis)

By default cache writes happen immediately. With `mcache.redis.transaction-aware=true`, a
`@CachePut` or `@CacheEvict` executed inside a Spring-managed transaction is applied only when the
transaction commits, and discarded on rollback, so the cache never holds data that the database
rolled back. Outside a transaction the setting has no effect.

> **Note:** with transaction awareness enabled, Spring Data Redis'
> `RedisCacheManager#getCacheConfigurations()` fails because the caches are wrapped in a
> `TransactionAwareCacheDecorator`; read a single cache configuration through `getCache(name)`
> and the decorator's `getTargetCache()` instead.

---

## Value serialization (Redis)

Values are written as JSON together with their Java type, so a value read from the cache has the
same class it had when it was stored: records, final classes, `Long`, `BigDecimal`, `LocalDate`,
`Instant`, enums, arrays and polymorphic collections all round-trip unchanged.

The serializer uses its own Jackson mapper, so changes to the application's web JSON settings do not
change the format of the data in Redis. `JacksonModule` beans in the context are registered on it.

### Restricting deserializable classes

Because the type is read from the stored JSON, restrict which classes may be instantiated:

```properties
mcache.redis.allowed-packages=com.example.catalog.dto,com.example.shared
```

Classes in `java.lang`, `java.util`, `java.time` and `java.math`, and arrays, are always allowed.
When the property is empty **every class is accepted** and a warning is logged at startup: set it
in production, especially if other systems can write to the same Redis instance.

### Known limitations

- Immutable JDK collections (`List.of`, `Set.of`, `Map.of`) come back as equal collections of the
  same interface (`List`, `Set`, `Map`), but not of the same implementation class.
- `Optional` values are not stored as such: Spring's cache abstraction unwraps `Optional` return
  values before storing them and wraps them again on read.

To replace the serializer, declare a `RedisSerializer<Object>` bean named `mcacheRedisValueSerializer`
(see below).

---

## Overriding defaults

All beans are registered with `@ConditionalOnMissingBean`, so you can override
any component by simply declaring your own bean:

```java
// Override the CacheManager entirely
@Bean
public CacheManager myCacheManager(RedisConnectionFactory factory) {
    return RedisCacheManager.builder(factory).build();
}

// Replace the key generator: the bean name must be "cacheKeyGenerator"
// (MCacheAutoConfiguration.KEY_GENERATOR_BEAN_NAME). KeyGenerator beans with other
// names are left alone and coexist with the library's one.
@Bean(MCacheAutoConfiguration.KEY_GENERATOR_BEAN_NAME)
public KeyGenerator cacheKeyGenerator() {
    return (target, method, params) -> method.getName();
}

// Override the TenantKeyResolver
@Bean
public TenantKeyResolver myResolver() {
    return () -> "FIXED_TENANT";
}

// Override the error handler
@Bean
public CacheErrorHandler myCacheErrorHandler() {
    return new MyCacheErrorHandler();
}

// Tune the library's RedisCacheManager without replacing it
// (requires spring-boot-cache, included in spring-boot-starter-cache)
@Bean
public RedisCacheManagerBuilderCustomizer statisticsCustomizer() {
    return builder -> builder.enableStatistics();
}

// Override the Redis value serializer (the bean name matters)
@Bean(MCacheRedisAutoConfiguration.VALUE_SERIALIZER_BEAN_NAME)
public RedisSerializer<Object> mcacheRedisValueSerializer() {
    return RedisSerializer.json();
}
```

---

## Integration example

```java
// 1. Implement TenantKeyResolver to enable per-tenant cache isolation
@Component
public class MyTenantKeyResolver implements TenantKeyResolver {
    @Autowired private TenantContext tenantContext;

    @Override
    public String resolveTenantKey() {
        return tenantContext.currentTenantId();
    }
}

// 2. Use the key generator in your service
@Service
public class ProductService {

    @Cacheable(value = "productCache", keyGenerator = "cacheKeyGenerator")
    public ProductDto findProductById(Long productId) {
        return productRepository.findById(productId);
    }

    @Cacheable(value = "productCache", keyGenerator = "cacheKeyGenerator")
    public List<ProductDto> findProducts(String category, BigDecimal minPrice, BigDecimal maxPrice) {
        return productRepository.findByCategoryAndPriceBetween(category, minPrice, maxPrice);
    }
}
```

```properties
# application.properties
mcache.tenant-aware=true
mcache.default-ttl=1h

mcache.caches.productCache.ttl=30m
mcache.caches.categoryCache.ttl=1d
```

---

## Building from source

```bash
# Unit tests, integration tests and coverage check
./mvnw verify

# Build and install to the local Maven repository
./mvnw clean install

# Build without tests
./mvnw clean install -DskipTests
```

`./mvnw verify` runs:

- **unit tests** (`*Test.java`, Surefire) with a mocked `RedisConnectionFactory`, no Redis needed;
- **integration tests** (`*IT.java`, Failsafe) against a real Redis started by
  [Testcontainers](https://testcontainers.com/). They need Docker; without it the Redis tests are
  skipped and the build stays green;
- **coverage** with JaCoCo on unit and integration tests together. The report is written to
  `target/site/jacoco/index.html` and the build fails below 80% line or 70% branch coverage.

---

## Project structure

```
src/main/java/it/sgamo/mcache/
├── autoconfigure/
│   ├── MCacheAutoConfiguration.java              Main auto-config: EnableCaching, KeyGenerator, error handler
│   ├── MCacheCachingConfigurer.java              CachingConfigurer that installs the error handler
│   ├── MCacheInMemoryAutoConfiguration.java      In-memory CacheManager when no other one exists
│   ├── MCacheProperties.java                     @ConfigurationProperties("mcache")
│   ├── MCacheRedisProperties.java                Redis settings (mcache.redis.*)
│   ├── MCacheSpec.java                           Per-cache settings (mcache.caches.<name>.*)
│   ├── MCacheRedisAutoConfiguration.java         RedisCacheManager (needs a RedisConnectionFactory bean)
│   └── MCacheRedisBuilderCustomizers.java        Applies RedisCacheManagerBuilderCustomizer beans
├── keygen/
│   ├── TenantKeyResolver.java                    Interface: implement to enable tenant-prefixed keys
│   ├── TenantAwareKeyGenerator.java              KeyGenerator implementation
│   └── NoOpTenantKeyResolver.java                Default resolver (no prefix)
├── redis/
│   ├── MCacheRedisSerializerFactory.java         Builds the JSON value serializer and its type validator
│   ├── MCacheJsonRedisSerializer.java            RedisSerializer that keeps the Java type of each value
│   └── MCacheTypeResolverBuilder.java            Jackson default typing for every non-primitive type
└── handler/
    └── LoggingCacheErrorHandler.java             Swallows cache errors and logs WARN

src/main/resources/
└── META-INF/spring/
    └── org.springframework.boot.autoconfigure.AutoConfiguration.imports
```

---

