# mcache-spring-boot-starter

A reusable **Spring Boot auto-configuration starter** for cache management.  
Drop it into any Spring Boot project to get a production-ready Redis cache layer with zero boilerplate.

---

## Compatibility

| Consumer project | Works? | Notes |
|---|---|---|
| Spring Boot 3.3.x + Java 21 | Yes | Fully tested |
| Spring Boot 3.0–3.2 + Java 21 | Yes | Should work — Boot 3.x autoconfiguration SPI is the same across all 3.x versions |
| Spring Boot 3.x + Java < 21 | No | Bytecode compiled with `--release 21`; JVM will refuse to load the classes |
| Spring Boot 2.x | No | Boot 2.x reads `spring.factories`; this library only registers via `AutoConfiguration.imports` (Boot 3.x mechanism) — autoconfiguration will not be picked up |

**Hard requirements:**
- Java 21 or higher
- Spring Boot 3.x (any patch version)

> **Note:** the library's parent POM is `3.3.3` but that only affects how the library itself is built, not what consumer versions are compatible with it.

---

## Features

| Feature | Description |
|---|---|
| **Auto-configured Redis cache** | `RedisCacheManager` configured from properties, active when `spring-data-redis` is on the classpath |
| **In-memory fallback** | `ConcurrentMapCacheManager` used automatically when Redis is absent (tests, local dev) |
| **Multi-tenant cache keys** | Pluggable `TenantKeyResolver` interface prefixes keys per tenant |
| **Per-cache TTL** | Each named cache can have its own TTL independently of the global default |
| **Resilient error handling** | `LoggingCacheErrorHandler` logs cache failures at WARN and never crashes the app |
| **Zero configuration needed** | Sensible defaults work out of the box — configure only what you need |

---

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

That's it. The starter registers itself automatically via Spring Boot's auto-configuration mechanism — no `@Import` or `@EnableXxx` needed.

---

## Configuration

All properties live under the `mcache` prefix.

### Minimal

```properties
# application.properties

# Default TTL for all caches (minutes). Default: 60
mcache.default-ttl-minutes=60
```

### Full example

```properties
# application.properties

# Enable tenant-prefixed keys (see TenantKeyResolver section below). Default: false
mcache.tenant-aware=true

# Default TTL for caches not listed below (minutes)
mcache.default-ttl-minutes=10080

# Named cache: inherits serializer and key prefix, overrides TTL only
mcache.caches[0].name=defaultCache
mcache.caches[0].ttl-minutes=10080

# Auth cache expires much faster
mcache.caches[1].name=authCache
mcache.caches[1].ttl-minutes=1
```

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
| `mcache.tenant-aware` | `boolean` | `false` | Prepend tenant key to cache keys |
| `mcache.default-ttl-minutes` | `long` | `60` | Default TTL in minutes |
| `mcache.caches[n].name` | `String` | — | Cache name (matches `@Cacheable(value = "...")`) |
| `mcache.caches[n].ttl-minutes` | `Long` | `null` (uses default) | TTL override for this cache |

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

---

## Multi-tenant cache keys (TenantKeyResolver)

To enable per-tenant cache isolation, implement the `TenantKeyResolver` interface
and register it as a Spring bean:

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

When no `TenantKeyResolver` bean is found in the context, the starter registers
`NoOpTenantKeyResolver` which returns `""` — keys are generated without any prefix.

---

## Error handling

The starter installs `LoggingCacheErrorHandler` globally. This means:

- Cache `GET` failure → **treated as a cache miss** (method executes normally)
- Cache `PUT` failure → **method result still returned** to the caller, just not cached
- Cache `EVICT` failure → **stale entries may remain** until TTL expires
- Cache `CLEAR` failure → **logged, application continues**

All failures are logged at `WARN` level with the cache name, key, and exception message:

```
WARN  LoggingCacheErrorHandler - Cache GET error on cache 'defaultCache' for key 'findProductById/42': Connection refused
```

This prevents Redis downtime from crashing the application.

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

---

## Fallback: in-memory cache (no Redis)

When `spring-data-redis` is **not** on the classpath, the starter automatically
uses `ConcurrentMapCacheManager` (Spring's built-in in-memory cache). This is
ideal for:

- Unit and integration tests
- Local development without Docker/Redis
- Microservices that don't need distributed caching

> **Note:** The in-memory cache has no TTL and no size limit. It is not suitable
> for production use with high-memory workloads. Add `spring-boot-starter-data-redis`
> and configure `spring.data.redis.*` for production.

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

// Override the key generator
@Bean
public KeyGenerator myKeyGenerator() {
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
mcache.default-ttl-minutes=60

mcache.caches[0].name=productCache
mcache.caches[0].ttl-minutes=30

mcache.caches[1].name=categoryCache
mcache.caches[1].ttl-minutes=1440
```

---

## Building from source

```bash
cd submodule-test/

# Build and install to local Maven repository
./mvnw clean install

# Build without tests
./mvnw clean install -DskipTests
```

---

## Project structure

```
src/main/java/it/sgamo/mcache/
├── autoconfigure/
│   ├── MCacheAutoConfiguration.java              Main auto-config: EnableCaching, KeyGenerator, fallback CacheManager
│   ├── MCacheErrorHandlerAutoConfiguration.java  Registers CacheErrorHandler (overridable)
│   ├── MCacheProperties.java                     @ConfigurationProperties("mcache")
│   ├── MCacheSpec.java                           Per-cache TTL override (mcache.caches[n])
│   └── MCacheRedisAutoConfiguration.java         RedisCacheManager (conditional on classpath)
├── keygen/
│   ├── TenantKeyResolver.java                    Interface: implement to enable tenant-prefixed keys
│   ├── TenantAwareKeyGenerator.java              KeyGenerator implementation
│   └── NoOpTenantKeyResolver.java                Default resolver (no prefix)
└── handler/
    └── LoggingCacheErrorHandler.java             Swallows cache errors and logs WARN

src/main/resources/
└── META-INF/spring/
    └── org.springframework.boot.autoconfigure.AutoConfiguration.imports
```

---

