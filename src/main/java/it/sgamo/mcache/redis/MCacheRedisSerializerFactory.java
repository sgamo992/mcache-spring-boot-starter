package it.sgamo.mcache.redis;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.data.redis.serializer.RedisSerializer;
import tools.jackson.databind.JacksonModule;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.jsontype.BasicPolymorphicTypeValidator;
import tools.jackson.databind.jsontype.PolymorphicTypeValidator;

import java.util.Collection;
import java.util.List;

/**
 * Builds the JSON serializer used for cache values stored in Redis.
 *
 * <p>The serializer is a {@link MCacheJsonRedisSerializer} backed by a Jackson 3 mapper whose default
 * typing covers every non-primitive type, final classes included (records, {@code Long},
 * {@code LocalDate}, immutable collections), so a value read back from the cache has the same class it
 * had when it was stored.
 *
 * <p>The serializer owns a dedicated mapper instead of reusing the application's one: web-oriented
 * customizations of the application mapper must not change the format of the data already in Redis.
 * Jackson modules can still be added explicitly.
 *
 * <p>Deserialization is restricted by a {@link PolymorphicTypeValidator}: classes in
 * {@link #ALWAYS_ALLOWED_PACKAGES} and arrays are always accepted, other classes only when their package
 * starts with one of the configured prefixes. With no configured prefix every class is accepted.
 *
 * <p>Known limitations: immutable JDK collections ({@code List.of}, {@code Set.of}, {@code Map.of}) are
 * restored as equal collections of the same interface but a different implementation class, and
 * {@code Optional} is written as its content (the cache abstraction unwraps it before storing anyway).
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class MCacheRedisSerializerFactory {

    /**
     * JDK package prefixes that are always accepted during deserialization.
     */
    public static final List<String> ALWAYS_ALLOWED_PACKAGES = List.of("java.lang", "java.util", "java.time", "java.math");

    /**
     * Creates the value serializer.
     *
     * @param allowedPackages package prefixes of the application classes that may be deserialized;
     *                        empty to accept every class
     * @param modules         additional Jackson modules to register (may be empty)
     * @return a JSON serializer that preserves the type of every cached value
     */
    public static RedisSerializer<Object> create(Collection<String> allowedPackages, Collection<? extends JacksonModule> modules) {
        var mapper = JsonMapper.builder()
                .setDefaultTyping(new MCacheTypeResolverBuilder(typeValidator(allowedPackages)))
                .addModules(modules)
                .build();
        return new MCacheJsonRedisSerializer(mapper);
    }

    /**
     * Creates the validator that decides which classes may be deserialized from the cache.
     *
     * @param allowedPackages package prefixes of the application classes; empty to accept every class
     * @return the type validator
     */
    public static PolymorphicTypeValidator typeValidator(Collection<String> allowedPackages) {
        var builder = BasicPolymorphicTypeValidator.builder().allowIfSubTypeIsArray();
        if (allowedPackages.isEmpty()) {
            return builder.allowIfBaseType(Object.class).build();
        }
        ALWAYS_ALLOWED_PACKAGES.stream()
                .map(MCacheRedisSerializerFactory::asPrefix)
                .forEach(builder::allowIfSubType);
        allowedPackages.stream()
                .map(String::trim)
                .filter(name -> !name.isEmpty())
                .map(MCacheRedisSerializerFactory::asPrefix)
                .forEach(builder::allowIfSubType);
        return builder.build();
    }

    /**
     * Turns a package name into a class-name prefix, so that {@code com.example} does not also match
     * {@code com.examples}.
     */
    private static String asPrefix(String packageName) {
        return packageName.endsWith(".") ? packageName : packageName + ".";
    }
}
