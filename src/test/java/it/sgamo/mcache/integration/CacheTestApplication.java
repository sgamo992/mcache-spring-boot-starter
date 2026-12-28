package it.sgamo.mcache.integration;

import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Minimal application used by the integration tests.
 *
 * <p>It enables Spring Boot auto-configuration exactly as a consuming application would, so the
 * library is picked up from its {@code AutoConfiguration.imports} file together with Spring Boot's
 * own Redis and cache auto-configurations. Component scanning is limited to this package, which
 * holds {@link CatalogService} and {@link MutableTenantKeyResolver}.
 */
@SpringBootApplication
public class CacheTestApplication {
}
