/**
 * Spring Boot auto-configuration of the cache layer and its configuration properties.
 *
 * <p>The classes in this package are loaded by Spring Boot through
 * {@code META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports}:
 * applications never reference them directly. Their supported surface is limited to:
 * <ul>
 *   <li>the {@code mcache.*} properties, described by {@link it.sgamo.mcache.autoconfigure.MCacheProperties},
 *       {@link it.sgamo.mcache.autoconfigure.MCacheRedisProperties} and
 *       {@link it.sgamo.mcache.autoconfigure.MCacheSpec};</li>
 *   <li>the bean names used to replace a default bean:
 *       {@link it.sgamo.mcache.autoconfigure.MCacheAutoConfiguration#KEY_GENERATOR_BEAN_NAME} and
 *       {@link it.sgamo.mcache.autoconfigure.MCacheRedisAutoConfiguration#VALUE_SERIALIZER_BEAN_NAME}.</li>
 * </ul>
 * <p>The auto-configuration classes themselves, their bean methods and conditions are internal and
 * may change in any release.
 */
package it.sgamo.mcache.autoconfigure;
